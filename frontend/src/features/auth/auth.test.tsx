import { screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cart, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";
import { saveRecoveryOperation } from "../../shared/api/recovery";

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=test-csrf-token; Path=/";
});

afterEach(() => {
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("customer authentication", () => {
  it("registers without creating a signed-in session", async () => {
    let registrationBody: unknown;
    let signInRequests = 0;
    server.use(
      http.post("*/api/v1/members", async ({ request }) => {
        registrationBody = await request.json();
        return HttpResponse.json(
          { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" },
          { status: 201, headers: { Location: "/api/v1/members/me" } },
        );
      }),
      http.post("*/api/v1/auth/session", () => {
        signInRequests += 1;
        return HttpResponse.json({ id: "30000000-0000-4000-8000-000000000001", username: "reader.one" });
      }),
    );
    const { user } = renderApp("/register");

    await user.type(await screen.findByLabelText("Username"), "Reader.One");
    await user.type(await screen.findByLabelText("Password"), "  Reader-Password-123  ");
    await user.type(await screen.findByLabelText("Contact email (optional)"), "reader@example.test");
    await user.click(screen.getByRole("button", { name: "Create account" }));

    expect(await screen.findByRole("status")).toHaveTextContent(/account was created/i);
    expect(registrationBody).toEqual({
      username: "Reader.One",
      password: "  Reader-Password-123  ",
      contactEmail: "reader@example.test",
    });
    expect(signInRequests).toBe(0);
    expect(screen.queryByText(/signed in as/i)).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Go to sign in" })).toBeInTheDocument();
  });

  it("keeps sign-in input transiently and shows generic credential and throttle feedback", async () => {
    let attempts = 0;
    server.use(
      http.post("*/api/v1/auth/session", () => {
        attempts += 1;
        if (attempts === 1) {
          return HttpResponse.json(
            problem(401, "INVALID_CREDENTIALS", "Invalid credentials", "No account matches reader.private."),
            { status: 401 },
          );
        }
        return HttpResponse.json(problem(429, "TOO_MANY_REQUESTS", "Try later"), {
          status: 429,
          headers: { "Retry-After": "30" },
        });
      }),
    );
    const { user } = renderApp("/sign-in");
    const username = await screen.findByLabelText("Username");
    const password = await screen.findByLabelText("Password");

    await user.type(username, "reader.private");
    await user.type(password, "  Exact-Password-123  ");
    await user.click(screen.getByRole("button", { name: "Sign in" }));

    let alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent(/username or password is incorrect/i);
    expect(alert).not.toHaveTextContent(/reader\.private|account matches/i);
    expect(username).toHaveValue("reader.private");
    expect(password).toHaveValue("  Exact-Password-123  ");
    expect(screen.queryByText(/signed in as/i)).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Sign in" }));
    alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent(/too many attempts/i);
    expect(alert).toHaveTextContent(/30 seconds/i);
  });

  it("associates server field feedback with the rejected registration input", async () => {
    let registrationRequests = 0;
    server.use(
      http.post("*/api/v1/members", () => {
        registrationRequests += 1;
        return HttpResponse.json(
          {
            ...problem(400, "VALIDATION_FAILED", "Invalid registration"),
            errors: [{ field: "username", reason: "Choose another username." }],
          },
          { status: 400 },
        );
      }),
    );
    const { user } = renderApp("/register");
    const username = await screen.findByLabelText("Username");

    await user.type(username, "reader.one");
    await user.type(await screen.findByLabelText("Password"), "Reader-Password-12345");
    await user.click(screen.getByRole("button", { name: "Create account" }));

    await waitFor(() => expect(registrationRequests).toBe(1));
    expect(username).toHaveAttribute("aria-invalid", "true");
    expect(username).toHaveAccessibleDescription("Choose another username.");
    expect(screen.getByRole("alert")).toBeInTheDocument();
    expect(screen.queryByText(/account created/i)).not.toBeInTheDocument();
  });

  it("keeps duplicate-registration feedback generic and does not report account creation", async () => {
    server.use(
      http.post("*/api/v1/members", () => HttpResponse.json(
        problem(409, "RESOURCE_CONFLICT", "Username already exists", "reader.existing is already registered."),
        { status: 409 },
      )),
    );
    const { user } = renderApp("/register");

    await user.type(await screen.findByLabelText("Username"), "reader.existing");
    await user.type(await screen.findByLabelText("Password"), "Reader-Password-12345");
    await user.click(screen.getByRole("button", { name: "Create account" }));

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent(/could not create your account/i);
    expect(alert).not.toHaveTextContent(/reader\.existing|already registered/i);
    expect(screen.queryByText(/account was created/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/signed in as/i)).not.toBeInTheDocument();
  });

  it("clears member recovery and private query data after sign-out", async () => {
    const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
    server.use(
      http.get("*/api/v1/home", () => HttpResponse.json({ sections: [] })),
      http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
    );
    const { user, queryClient } = renderApp("/register", member);
    await screen.findByText("Signed in as reader.one");
    await queryClient.fetchQuery({
      queryKey: ["private", "orders"],
      queryFn: async () => ["member order"],
      meta: { private: true },
    });
    saveRecoveryOperation(member.id, {
      kind: "buy-again",
      key: "20000000-0000-4000-8000-000000000001",
      orderId: "40000000-0000-4000-8000-000000000001",
    });

    let signedIn = true;
    server.use(
      http.get("*/api/v1/members/me", () => signedIn
        ? HttpResponse.json(member)
        : HttpResponse.json(problem(401, "AUTHENTICATION_REQUIRED", "Authentication Required"), { status: 401 }),
      ),
      http.post("*/api/v1/auth/logout", () => {
        signedIn = false;
        return new HttpResponse(null, { status: 204 });
      }),
    );

    await user.click(screen.getByRole("button", { name: "Sign out" }));

    expect(await screen.findByRole("link", { name: "Sign in" })).toBeVisible();
    expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
    expect(queryClient.getQueryCache().find({ queryKey: ["private", "orders"] })).toBeUndefined();
  });

  it("clears session and private data, then surfaces recovery-removal failure on sign-out", async () => {
    const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
    server.use(
      http.get("*/api/v1/home", () => HttpResponse.json({ sections: [] })),
      http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
    );
    const { user, queryClient } = renderApp("/register", member);
    await screen.findByText("Signed in as reader.one");
    await queryClient.fetchQuery({
      queryKey: ["private", "orders"],
      queryFn: async () => ["member order"],
      meta: { private: true },
    });
    saveRecoveryOperation(member.id, {
      kind: "buy-again",
      key: "20000000-0000-4000-8000-000000000001",
      orderId: "40000000-0000-4000-8000-000000000001",
    });

    let signedIn = true;
    server.use(
      http.get("*/api/v1/members/me", () => signedIn
        ? HttpResponse.json(member)
        : HttpResponse.json(problem(401, "AUTHENTICATION_REQUIRED", "Authentication Required"), { status: 401 }),
      ),
      http.post("*/api/v1/auth/logout", () => {
        signedIn = false;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    vi.spyOn(Storage.prototype, "removeItem").mockImplementation(() => {
      throw new DOMException("blocked");
    });

    await user.click(screen.getByRole("button", { name: "Sign out" }));

    expect(screen.getAllByText("The request could not be completed.")).toHaveLength(2);
    expect(screen.queryByText("Signed in as reader.one")).not.toBeInTheDocument();
    expect(queryClient.getQueryData(["session"])).toBeNull();
    expect(queryClient.getQueryCache().find({ queryKey: ["private", "orders"] })).toBeUndefined();
  });
});
