import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { cart, cartLine, inr, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

describe("basket", () => {
  it("shows loading before the basket response arrives", async () => {
    let releaseResponse: () => void = () => {};
    let signalCartRequest: () => void = () => {};
    const responseGate = new Promise<void>((resolve) => {
      releaseResponse = resolve;
    });
    const requestStarted = new Promise<void>((resolve) => {
      signalCartRequest = resolve;
    });
    server.use(
      http.get("*/api/v1/cart", async () => {
        signalCartRequest();
        await responseGate;
        return HttpResponse.json(cart());
      }),
    );

    renderApp("/cart");

    await requestStarted;
    expect(await screen.findByText("Loading your basket…")).toBeVisible();
    releaseResponse();
    expect(await screen.findByRole("heading", { name: "Your basket is empty" })).toBeVisible();
  });

  it("shows a distinct empty state for a guest", async () => {
    server.use(http.get("*/api/v1/cart", () => HttpResponse.json(cart())));

    renderApp("/cart");

    expect(await screen.findByRole("heading", { name: "Your basket is empty" })).toBeVisible();
    expect(screen.getAllByRole("link", { name: "Browse books" })).not.toHaveLength(0);
  });

  it("renders server totals and replaces a line quantity with the returned basket", async () => {
    let currentCart = cart([cartLine({ quantity: 2, lineTotal: inr(998) })]);
    currentCart = {
      ...currentCart,
      itemCount: 2,
      totals: {
        subtotal: inr(998),
        tax: inr(50),
        delivery: inr(40),
        couponDiscount: inr(0),
        pointsValue: inr(0),
        payable: inr(1088),
      },
    };
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(currentCart)),
      http.put("*/api/v1/cart/items/:bookFormatId", async ({ request }) => {
        const { quantity } = await request.json() as { quantity: number };
        currentCart = {
          ...currentCart,
          items: [cartLine({ quantity, lineTotal: inr(quantity * 499) })],
          itemCount: quantity,
          totals: {
            subtotal: inr(quantity * 499),
            tax: inr(quantity * 25),
            delivery: inr(40),
            couponDiscount: inr(0),
            pointsValue: inr(0),
            payable: inr(quantity * 499 + quantity * 25 + 40),
          },
        };
        return HttpResponse.json(currentCart);
      }),
    );

    renderApp("/cart");

    const line = await screen.findByRole("article", { name: "PAPERBACK basket line" });
    expect(within(line).getByLabelText("Quantity for PAPERBACK")).toHaveValue(2);
    expect(screen.getByText("₹1,088.00")).toBeVisible();

    fireEvent.change(within(line).getByLabelText("Quantity for PAPERBACK"), { target: { value: "3" } });
    fireEvent.click(within(line).getByRole("button", { name: "Update PAPERBACK quantity" }));

    await waitFor(() => expect(within(line).getByLabelText("Quantity for PAPERBACK")).toHaveValue(3));
    expect(await screen.findByRole("link", { name: "Basket (3)" })).toBeVisible();
    expect(screen.getByText("₹1,612.00")).toBeVisible();
  });

  it("keeps unavailable lines visible and offers correction or removal without implying reservation", async () => {
    server.use(
      http.get("*/api/v1/cart", () =>
        HttpResponse.json(cart([cartLine({ available: false, quantity: 4, lineTotal: inr(1996) })])),
      ),
      http.put("*/api/v1/cart/items/:bookFormatId", () =>
        HttpResponse.json(cart([cartLine({ quantity: 1, lineTotal: inr(499) })])),
      ),
    );

    renderApp("/cart");

    const line = await screen.findByRole("article", { name: "PAPERBACK basket line" });
    expect(within(line).getByText("This quantity is currently unavailable.")).toBeVisible();
    expect(within(line).getByLabelText("Quantity for PAPERBACK")).toBeEnabled();
    expect(within(line).getByRole("button", { name: "Remove PAPERBACK" })).toBeEnabled();
    expect(screen.queryByText(/reserved/i)).not.toBeInTheDocument();

    fireEvent.change(within(line).getByLabelText("Quantity for PAPERBACK"), { target: { value: "1" } });
    fireEvent.click(within(line).getByRole("button", { name: "Update PAPERBACK quantity" }));
    await waitFor(() => expect(within(line).queryByText("This quantity is currently unavailable.")).not.toBeInTheDocument());
  });

  it("reports basket read failures instead of rendering an empty basket", async () => {
    server.use(
      http.get("*/api/v1/cart", () =>
        HttpResponse.json(problem(503, "SERVICE_UNAVAILABLE", "Service Unavailable"), { status: 503 }),
      ),
    );

    renderApp("/cart");

    expect(await screen.findByRole("alert")).toBeVisible();
    expect(screen.queryByRole("heading", { name: "Your basket is empty" })).not.toBeInTheDocument();
  });
});
