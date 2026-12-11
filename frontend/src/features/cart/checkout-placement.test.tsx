import { fireEvent, screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { components } from "../../shared/api/schema";
import { cart, cartLine, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

type Address = components["schemas"]["DeliveryAddress"];
type CheckoutQuote = components["schemas"]["CheckoutQuote"];
type Order = components["schemas"]["Order"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const addressId = "70000000-0000-4000-8000-000000000001";
const orderId = "80000000-0000-4000-8000-000000000001";

function address(): Address {
  return {
    id: addressId,
    recipientName: "Ravi Reader",
    contactPhone: "+919876543210",
    addressLine1: "12 Paper Lane",
    locality: "Pune",
    region: "Maharashtra",
    postalCode: "411001",
    countryCode: "IN",
    label: "Home",
    isDefault: true,
    createdAt: "2026-12-01T10:00:00Z",
    updatedAt: "2026-12-01T10:00:00Z",
  };
}

function quote(reviewToken = "a".repeat(64)): CheckoutQuote {
  return {
    reviewToken,
    items: [{
      bookFormatId: "60000000-0000-4000-8000-000000000002",
      title: "The Lantern Archive",
      format: "PAPERBACK",
      deliveryClass: "PHYSICAL",
      quantity: 1,
      unitPrice: 499,
      lineTotal: 499,
    }],
    totals: { subtotal: 499, tax: 25, delivery: 40, couponDiscount: 0, pointsValue: 0, payable: 564 },
    deliveryAddress: {
      recipientName: "Ravi Reader",
      contactPhone: "+919876543210",
      addressLine1: "12 Paper Lane",
      locality: "Pune",
      region: "Maharashtra",
      postalCode: "411001",
      countryCode: "IN",
    },
    deliveryEstimate: { estimatedDeliveryDate: "2026-12-15", approximate: true },
    currency: "INR",
  };
}

function pendingOrder(): Order {
  const timestamp = "2026-12-09T10:00:00Z";
  return {
    id: orderId,
    placedAt: timestamp,
    expiresAt: "2026-12-09T11:00:00Z",
    status: "PENDING_PAYMENT",
    items: [{
      bookFormatId: "60000000-0000-4000-8000-000000000002",
      title: "The Lantern Archive",
      format: "PAPERBACK",
      deliveryClass: "PHYSICAL",
      quantity: 1,
      unitPrice: 499,
      lineTotal: 499,
    }],
    totals: { subtotal: 499, tax: 25, delivery: 40, couponDiscount: 0, pointsValue: 0, payable: 564 },
    currency: "INR",
    statusHistory: [{ status: "PENDING_PAYMENT", changedAt: timestamp }],
  };
}

function installCheckoutHandlers() {
  server.use(
    http.get("*/api/v1/cart", () => HttpResponse.json(cart([cartLine()]))),
    http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([address()])),
    http.get("*/api/v1/checkout/quote", () => HttpResponse.json(quote())),
  );
}

afterEach(() => {
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("checkout order placement", () => {
  it("requires explicit acceptance and sends only the current server review and owned address", async () => {
    installCheckoutHandlers();
    let submitted: { body: unknown; key: string | null } | undefined;
    server.use(http.post("*/api/v1/orders", async ({ request }) => {
      submitted = {
        body: await request.json(),
        key: request.headers.get("Idempotency-Key"),
      };
      return HttpResponse.json(pendingOrder(), { status: 201 });
    }));

    const { router } = renderApp("/checkout", member);
    const accept = await screen.findByRole("checkbox", { name: "I accept the current checkout terms" });
    const placeOrder = screen.getByRole("button", { name: "Place order" });

    expect(placeOrder).toBeDisabled();
    fireEvent.click(accept);
    expect(placeOrder).toBeEnabled();
    fireEvent.click(placeOrder);

    await waitFor(() => expect(router.state.location.pathname).toBe(`/orders/${orderId}/payment`));
    expect(submitted?.body).toEqual({ reviewToken: "a".repeat(64), addressId });
    expect(submitted?.key).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
  });

  it("refreshes the shared basket query after successful order placement", async () => {
    let currentCart = cart([cartLine()]);
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(currentCart)),
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([address()])),
      http.get("*/api/v1/checkout/quote", () => HttpResponse.json(quote())),
      http.post("*/api/v1/orders", () => {
        currentCart = cart([]);
        return HttpResponse.json(pendingOrder(), { status: 201 });
      }),
    );

    const { router } = renderApp("/checkout", member);
    fireEvent.click(await screen.findByRole("checkbox", { name: "I accept the current checkout terms" }));
    fireEvent.click(screen.getByRole("button", { name: "Place order" }));

    await waitFor(() => expect(router.state.location.pathname).toBe(`/orders/${orderId}/payment`));
    expect(await screen.findByRole("link", { name: "Basket (0)" })).toBeVisible();
  });

  it("invalidates stale terms and requires fresh acceptance before a new placement", async () => {
    let quoteReads = 0;
    let placementCount = 0;
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(cart([cartLine()]))),
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([address()])),
      http.get("*/api/v1/checkout/quote", () => {
        quoteReads += 1;
        return HttpResponse.json(quote(quoteReads === 1 ? "a".repeat(64) : "b".repeat(64)));
      }),
      http.post("*/api/v1/orders", async ({ request }) => {
        placementCount += 1;
        if (placementCount === 1) {
          expect(await request.json()).toEqual({ reviewToken: "a".repeat(64), addressId });
          return HttpResponse.json(problem(409, "RESOURCE_CONFLICT", "Checkout changed", "Checkout terms changed."), {
            status: 409,
          });
        }
        expect(await request.json()).toEqual({ reviewToken: "b".repeat(64), addressId });
        return HttpResponse.json(pendingOrder(), { status: 201 });
      }),
    );

    const { router } = renderApp("/checkout", member);
    fireEvent.click(await screen.findByRole("checkbox", { name: "I accept the current checkout terms" }));
    fireEvent.click(screen.getByRole("button", { name: "Place order" }));

    expect(await screen.findByText("Checkout terms changed. Review and accept the current terms again.")).toBeVisible();
    await waitFor(() => expect(quoteReads).toBeGreaterThan(1));
    const accept = screen.getByRole("checkbox", { name: "I accept the current checkout terms" });
    expect(accept).not.toBeChecked();
    expect(screen.getByRole("button", { name: "Place order" })).toBeDisabled();

    fireEvent.click(accept);
    fireEvent.click(screen.getByRole("button", { name: "Place order" }));
    await waitFor(() => expect(router.state.location.pathname).toBe(`/orders/${orderId}/payment`));
    expect(placementCount).toBe(2);
  });

  it("retries an interrupted placement with the persisted original key and intent", async () => {
    installCheckoutHandlers();
    const submissions: Array<{ body: unknown; key: string | null }> = [];
    server.use(http.post("*/api/v1/orders", async ({ request }) => {
      submissions.push({
        body: await request.json(),
        key: request.headers.get("Idempotency-Key"),
      });
      if (submissions.length === 1) {
        return HttpResponse.error();
      }
      return HttpResponse.json(pendingOrder(), { status: 201 });
    }));

    const { router } = renderApp("/checkout", member);
    fireEvent.click(await screen.findByRole("checkbox", { name: "I accept the current checkout terms" }));
    fireEvent.click(screen.getByRole("button", { name: "Place order" }));

    expect(await screen.findByText(/could not be reached/i)).toBeVisible();
    const saved = localStorage.getItem("bookworm.recovery.v1");
    expect(saved).toContain('"kind":"place-order"');
    fireEvent.click(screen.getByRole("button", { name: "Retry order placement" }));

    await waitFor(() => expect(router.state.location.pathname).toBe(`/orders/${orderId}/payment`));
    expect(submissions).toHaveLength(2);
    expect(submissions[1]).toEqual(submissions[0]);
  });

  it("sends only one placement when the action is activated repeatedly", async () => {
    installCheckoutHandlers();
    let submissions = 0;
    server.use(http.post("*/api/v1/orders", () => {
      submissions += 1;
      return HttpResponse.json(pendingOrder(), { status: 201 });
    }));

    const { router } = renderApp("/checkout", member);
    fireEvent.click(await screen.findByRole("checkbox", { name: "I accept the current checkout terms" }));
    const placeOrder = screen.getByRole("button", { name: "Place order" });
    fireEvent.click(placeOrder);
    fireEvent.click(placeOrder);

    await waitFor(() => expect(router.state.location.pathname).toBe(`/orders/${orderId}/payment`));
    expect(submissions).toBe(1);
  });
});
