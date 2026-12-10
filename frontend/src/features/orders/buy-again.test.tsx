import { screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, describe, expect, it } from "vitest";
import type { components } from "../../shared/api/schema";
import { problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

type Order = components["schemas"]["Order"];
type Cart = components["schemas"]["Cart"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const orderId = "80000000-0000-4000-8000-000000000001";
const buyAgainPath = `*/api/v1/orders/${orderId}/buy-again`;

function confirmedOrder(): Order {
  const timestamp = "2026-12-09T10:00:00Z";
  return {
    id: orderId,
    placedAt: timestamp,
    expiresAt: "2026-12-09T11:00:00Z",
    confirmedAt: "2026-12-09T10:05:00Z",
    status: "CONFIRMED",
    items: [{
      bookFormatId: "60000000-0000-4000-8000-000000000002",
      title: "The Lantern Archive",
      format: "PAPERBACK",
      deliveryClass: "PHYSICAL",
      quantity: 2,
      unitPrice: 499,
      lineTotal: 998,
    }],
    totals: {
      subtotal: 998,
      tax: 50,
      delivery: 40,
      couponDiscount: 0,
      pointsValue: 0,
      payable: 1088,
    },
    currency: "INR",
    deliveryAddress: {
      recipientName: "Original Order Recipient",
      contactPhone: "+919876543210",
      addressLine1: "12 Paper Lane",
      locality: "Pune",
      region: "Maharashtra",
      postalCode: "411001",
      countryCode: "IN",
    },
    statusHistory: [
      { status: "PENDING_PAYMENT", changedAt: timestamp },
      { status: "CONFIRMED", changedAt: "2026-12-09T10:05:00Z" },
    ],
  };
}

function currentBasket(): Cart {
  return {
    items: [{
      bookId: "40000000-0000-0000-0000-000000000001",
      bookFormatId: "60000000-0000-4000-8000-000000000002",
      formatCode: "PAPERBACK",
      quantity: 2,
      unitPrice: { amount: 699, currency: "INR" },
      lineTotal: { amount: 1398, currency: "INR" },
      physical: true,
      available: true,
    }],
    itemCount: 2,
    totals: {
      subtotal: { amount: 1398, currency: "INR" },
      tax: { amount: 70, currency: "INR" },
      delivery: { amount: 40, currency: "INR" },
      couponDiscount: { amount: 0, currency: "INR" },
      pointsValue: { amount: 0, currency: "INR" },
      payable: { amount: 1508, currency: "INR" },
    },
  };
}

afterEach(() => {
  localStorage.clear();
});

describe("Buy Again", () => {
  it("persists only the order and key before sending, then retries an interrupted merge with the same key", async () => {
    const sent: Array<{ key: string | null; body: string; storage: string | null }> = [];
    let orderWrites = 0;
    let paymentWrites = 0;
    server.use(
      http.get(`*/api/v1/orders/${orderId}`, () => HttpResponse.json(confirmedOrder())),
      http.post(buyAgainPath, async ({ request }) => {
        sent.push({
          key: request.headers.get("Idempotency-Key"),
          body: await request.text(),
          storage: localStorage.getItem("bookworm.recovery.v1"),
        });
        if (sent.length === 1) {
          return HttpResponse.error();
        }
        return HttpResponse.json(currentBasket());
      }),
      http.post("*/api/v1/orders", () => {
        orderWrites += 1;
        return HttpResponse.json({});
      }),
      http.post(`*/api/v1/orders/${orderId}/payments`, () => {
        paymentWrites += 1;
        return HttpResponse.json({});
      }),
    );

    const { user, router } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Buy Again" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(/could not be reached/i);
    const saved = localStorage.getItem("bookworm.recovery.v1") ?? "";
    expect(saved).toContain('"kind":"buy-again"');
    expect(saved).toContain(`"orderId":"${orderId}"`);
    expect(saved).not.toContain("Original Order Recipient");
    expect(saved).not.toContain('"unitPrice"');
    expect(saved).not.toContain("addressId");
    expect(saved).not.toContain("coupon");
    expect(saved).not.toContain("points");
    expect(saved).not.toContain("payment");
    expect(sent[0].storage).toContain('"kind":"buy-again"');
    expect(sent[0].key).toMatch(/^"[0-9a-f-]{36}"$/i);

    await user.click(screen.getByRole("button", { name: "Retry Buy Again" }));
    expect(await screen.findByRole("heading", { name: "Your basket" })).toBeVisible();
    expect(screen.getAllByText(/₹1,398/).length).toBeGreaterThan(0);
    await waitFor(() => expect(sent).toHaveLength(2));
    expect(sent[1]).toEqual(sent[0]);
    expect(sent[0].body).toBe("");
    expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
    expect(router.state.location.pathname).toBe("/cart");
    expect(orderWrites).toBe(0);
    expect(paymentWrites).toBe(0);
  });

  it("surfaces every unavailable line without changing the basket or creating an order", async () => {
    let orderWrites = 0;
    let paymentWrites = 0;
    const unavailable = {
      ...problem(409, "BUY_AGAIN_UNAVAILABLE", "Buy Again Unavailable"),
      errors: [
        { field: "bookFormatId/60000000-0000-4000-8000-000000000002", reason: "There is not enough shared stock." },
        { field: "bookFormatId/60000000-0000-4000-8000-000000000099", reason: "This format is no longer available." },
      ],
    };
    server.use(
      http.get(`*/api/v1/orders/${orderId}`, () => HttpResponse.json(confirmedOrder())),
      http.post(buyAgainPath, () => HttpResponse.json(unavailable, { status: 409 })),
      http.post("*/api/v1/orders", () => {
        orderWrites += 1;
        return HttpResponse.json({});
      }),
      http.post(`*/api/v1/orders/${orderId}/payments`, () => {
        paymentWrites += 1;
        return HttpResponse.json({});
      }),
    );

    const { user, router } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Buy Again" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(/There is not enough shared stock/);
    expect(screen.getByRole("alert")).toHaveTextContent(/This format is no longer available/);
    expect(router.state.location.pathname).toBe(`/orders/${orderId}`);
    expect(screen.queryByRole("heading", { name: "Your basket" })).not.toBeInTheDocument();
    expect(orderWrites).toBe(0);
    expect(paymentWrites).toBe(0);
  });

  it("does not offer Buy Again for an unconfirmed order", async () => {
    server.use(
      http.get(`*/api/v1/orders/${orderId}`, () => HttpResponse.json({
        ...confirmedOrder(),
        status: "PENDING_PAYMENT",
      })),
    );

    renderApp(`/orders/${orderId}`, member);

    expect((await screen.findAllByText("PENDING_PAYMENT")).length).toBeGreaterThan(0);
    expect(screen.queryByRole("button", { name: "Buy Again" })).not.toBeInTheDocument();
  });
});
