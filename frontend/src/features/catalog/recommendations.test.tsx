import { act, screen, waitFor, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { bookDetail, bookSummary, cart, ids, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

const memberA = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const memberB = { id: "30000000-0000-4000-8000-000000000002", username: "reader.two" };
const recommendationsPath = "*/api/v1/members/me/recommendations";

describe("member recommendations", () => {
  it("shows recommendations in server order and opens a title by keyboard", async () => {
    const first = bookSummary({ id: ids.lanternBook, title: "First suggestion" });
    const second = bookSummary({ id: ids.orbitBook, title: "Second suggestion" });
    server.use(
      http.get(recommendationsPath, () => HttpResponse.json({ items: [first, second] })),
      http.get("*/api/v1/books/:bookId", ({ params }) =>
        HttpResponse.json(bookDetail({ id: String(params.bookId), title: "Second suggestion" })),
      ),
      http.get("*/api/v1/books/:bookId/related", () => HttpResponse.json([])),
      http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
    );
    const { user, router } = renderApp("/recommendations", memberA);

    await screen.findByText("Signed in as reader.one");
    const list = await screen.findByRole("list", { name: "Your recommendations" });
    const links = within(list).getAllByRole("link");
    expect(links.map((link) => link.textContent)).toEqual(["First suggestion", "Second suggestion"]);
    expect(links[1]).toHaveAttribute("href", `/books/${ids.orbitBook}`);

    links[1].focus();
    await user.keyboard("{Enter}");
    expect(await screen.findByRole("heading", { level: 1, name: "Second suggestion" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/books/${ids.orbitBook}`);
  });

  it("offers sign-in to a guest without requesting private recommendations", async () => {
    let requestCount = 0;
    server.use(
      http.get(recommendationsPath, () => {
        requestCount += 1;
        return HttpResponse.json({ items: [] });
      }),
    );
    renderApp("/recommendations");

    expect(await screen.findByRole("heading", { name: "Sign in to view your recommendations" }))
      .toBeInTheDocument();
    expect(within(screen.getByRole("region", { name: "Sign in to view your recommendations" }))
      .getByRole("link", { name: "Sign in" })).toHaveAttribute("href", "/sign-in");
    expect(requestCount).toBe(0);
  });

  it("does not restore a delayed prior-member result after an account switch", async () => {
    let currentMember = memberA;
    let signalRequest: (() => void) | undefined;
    let releaseResponse: (() => void) | undefined;
    const requestStarted = new Promise<void>((resolve) => {
      signalRequest = resolve;
    });
    const responseGate = new Promise<void>((resolve) => {
      releaseResponse = resolve;
    });
    const oldSuggestion = bookSummary({ id: ids.lanternBook, title: "Private to the first member" });
    const newSuggestion = bookSummary({ id: ids.orbitBook, title: "Private to the second member" });
    server.use(
      http.get(recommendationsPath, async () => {
        if (currentMember.id === memberA.id) {
          signalRequest?.();
          await responseGate;
          return HttpResponse.json({ items: [oldSuggestion] });
        }
        return HttpResponse.json({ items: [newSuggestion] });
      }),
    );
    const { queryClient } = renderApp("/recommendations", memberA);
    server.use(http.get("*/api/v1/members/me", () => HttpResponse.json(currentMember)));

    await requestStarted;
    await act(async () => {
      currentMember = memberB;
      await queryClient.invalidateQueries({ queryKey: ["session"], exact: true });
    });
    expect(await screen.findByText("Private to the second member")).toBeInTheDocument();
    expect(screen.queryByText("Private to the first member")).not.toBeInTheDocument();

    await act(async () => {
      releaseResponse?.();
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
    await waitFor(() => {
      expect(screen.queryByText("Private to the first member")).not.toBeInTheDocument();
      expect(screen.getByText("Private to the second member")).toBeInTheDocument();
    });
  });

  it("does not restore a previous member's list after sign-out and browser Back", async () => {
    let signedIn = true;
    server.use(
      http.get(recommendationsPath, () =>
        HttpResponse.json({ items: [bookSummary({ title: "Previous member title" })] }),
      ),
      http.get("*/api/v1/books/:bookId", ({ params }) =>
        HttpResponse.json(bookDetail({ id: String(params.bookId) })),
      ),
      http.get("*/api/v1/books/:bookId/related", () => HttpResponse.json([])),
      http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
    );
    const { user, router } = renderApp("/recommendations", memberA);
    server.use(
      http.get("*/api/v1/members/me", () => signedIn
        ? HttpResponse.json(memberA)
        : HttpResponse.json(problem(401, "AUTHENTICATION_REQUIRED", "Authentication Required"), { status: 401 })),
      http.post("*/api/v1/auth/logout", () => {
        signedIn = false;
        return new HttpResponse(null, { status: 204 });
      }),
    );

    await user.click(await screen.findByRole("link", { name: "Previous member title" }));
    await screen.findByRole("heading", { level: 1, name: "The Lantern Archive" });
    await user.click(screen.getByRole("button", { name: "Sign out" }));
    await screen.findByRole("link", { name: "Sign in" });
    await act(async () => {
      await router.navigate(-1);
    });

    expect(await screen.findByRole("heading", { name: "Sign in to view your recommendations" }))
      .toBeInTheDocument();
    expect(screen.queryByText("Previous member title")).not.toBeInTheDocument();
  });

  describe("recommendation fallback and request states", () => {
    it("uses neutral copy for a curated list without claiming an order-history cause", async () => {
      server.use(
        http.get(recommendationsPath, () =>
          HttpResponse.json({ items: [bookSummary({ title: "A curated suggestion" })] }),
        ),
      );
      renderApp("/recommendations", memberA);

      expect(await screen.findByText("A curated suggestion")).toBeInTheDocument();
      expect(screen.getByText(/may reflect eligible order history or curated picks/i)).toBeInTheDocument();
      expect(screen.queryByText(/you bought|based on your orders/i)).not.toBeInTheDocument();
    });

    it("keeps loading distinct from an empty successful result and offers catalogue browsing", async () => {
      let releaseResponse: (() => void) | undefined;
      const responseGate = new Promise<void>((resolve) => {
        releaseResponse = resolve;
      });
      server.use(
        http.get(recommendationsPath, async () => {
          await responseGate;
          return HttpResponse.json({ items: [] });
        }),
      );
      const { user, router } = renderApp("/recommendations", memberA);

      expect(await screen.findByText("Loading your recommendations…")).toBeInTheDocument();
      expect(screen.queryByRole("heading", { name: "No recommendations right now" })).not.toBeInTheDocument();
      await act(async () => {
        releaseResponse?.();
      });
      expect(await screen.findByRole("heading", { name: "No recommendations right now" })).toBeInTheDocument();
      expect(screen.getByRole("status")).toHaveTextContent("There are no book suggestions");
      const browseLink = within(screen.getByRole("main")).getByRole("link", { name: "Browse books" });
      expect(browseLink).toHaveAttribute("href", "/books");
      browseLink.focus();
      await user.keyboard("{Enter}");
      expect(router.state.location.pathname).toBe("/books");
    });

    it.each([400, 500, 503])("shows a %i failure instead of fallback and manually retries", async (status) => {
      let requestCount = 0;
      server.use(
        http.get(recommendationsPath, () => {
          requestCount += 1;
          return requestCount === 1
            ? HttpResponse.json(problem(status, "INTERNAL_ERROR", "Recommendation request failed"), { status })
            : HttpResponse.json({ items: [bookSummary({ title: "Available after retry" })] });
        }),
      );
      const { user } = renderApp("/recommendations", memberA);

      expect(await screen.findByRole("alert")).toBeInTheDocument();
      expect(screen.queryByRole("list", { name: "Your recommendations" })).not.toBeInTheDocument();
      const retry = screen.getByRole("button", { name: "Try again" });
      retry.focus();
      await user.keyboard("{Enter}");
      expect(await screen.findByText("Available after retry")).toBeInTheDocument();
      expect(requestCount).toBe(2);
    });

    it("manually retries a network failure without presenting fallback content", async () => {
      let requestCount = 0;
      server.use(
        http.get(recommendationsPath, () => {
          requestCount += 1;
          return requestCount === 1
            ? HttpResponse.error()
            : HttpResponse.json({ items: [bookSummary({ title: "Available after reconnect" })] });
        }),
      );
      const { user } = renderApp("/recommendations", memberA);

      expect(await screen.findByRole("alert")).toBeInTheDocument();
      expect(screen.queryByRole("list", { name: "Your recommendations" })).not.toBeInTheDocument();
      await user.click(screen.getByRole("button", { name: "Try again" }));
      expect(await screen.findByText("Available after reconnect")).toBeInTheDocument();
      expect(requestCount).toBe(2);
    });
  });

  it("clears the visible list and prompts for sign-in when the protected read expires", async () => {
    const suggestion = bookSummary({ title: "Visible before expiry" });
    let expired = false;
    server.use(
      http.get(recommendationsPath, () => expired
        ? HttpResponse.json(problem(401, "AUTHENTICATION_REQUIRED", "Authentication Required"), {
            status: 401,
            headers: { "Content-Type": "application/problem+json" },
          })
        : HttpResponse.json({ items: [suggestion] })),
    );
    const { queryClient } = renderApp("/recommendations", memberA);

    expect(await screen.findByText("Visible before expiry")).toBeInTheDocument();
    expired = true;
    await act(async () => {
      await queryClient.invalidateQueries({
        queryKey: ["member", memberA.id, "recommendations"],
        exact: true,
      });
    });

    expect(await screen.findByRole("region", { name: "Sign in to view your recommendations" }))
      .toBeInTheDocument();
    expect(screen.queryByText("Visible before expiry")).not.toBeInTheDocument();
  });
});
