import { screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, describe, expect, it } from "vitest";
import type { components } from "../../shared/api/schema";
import { problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

type Order = components["schemas"]["Order"];
type OrderPage = components["schemas"]["OrderPage"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const orderId = "80000000-0000-4000-8000-000000000001";
const secondOrderId = "80000000-0000-4000-8000-000000000002";
const orderPath = (id = orderId) => `*/api/v1/orders/${id}`;

function order(
  status: Order["status"] = "CONFIRMED",
  id = orderId,
): Order {
  const timestamp = "2026-12-09T10:00:00Z";
  return {
    id,
    placedAt: timestamp,
    expiresAt: "2026-12-09T11:00:00Z",
    confirmedAt: status === "CONFIRMED" ? "2026-12-09T10:05:00Z" : undefined,
    status,
    estimatedDeliveryDate: "2026-12-15",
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
      recipientName: "Order Snapshot Recipient",
      contactPhone: "+919876543210",
      addressLine1: "12 Paper Lane",
      locality: "Pune",
      region: "Maharashtra",
      postalCode: "411001",
      countryCode: "IN",
    },
    statusHistory: [
      { status: "PENDING_PAYMENT", changedAt: timestamp },
      { status, changedAt: "2026-12-09T10:05:00Z" },
    ],
  };
}

function orderPage(items: Order[], page = 0, size = 20, totalElements = items.length): OrderPage {
  return { items, page, size, totalElements };
}

afterEach(() => {
  localStorage.clear();
});

describe("order history and detail", () => {
  it("announces loading and renders an empty history without inventing order data", async () => {
    server.use(
      http.get("*/api/v1/orders", async () => {
        await new Promise((resolve) => setTimeout(resolve, 40));
        return HttpResponse.json(orderPage([]));
      }),
    );

    renderApp("/orders", member);

    expect(await screen.findByText("Loading your order history…")).toBeVisible();
    expect(await screen.findByRole("heading", { name: "No orders yet" })).toBeVisible();
    expect(screen.getByText(/place an order/i)).toBeVisible();
  });

  it("requests and navigates newest-first pages using only page and size query state", async () => {
    const calls: Array<{ page: string | null; size: string | null }> = [];
    server.use(
      http.get("*/api/v1/orders", ({ request }) => {
        const url = new URL(request.url);
        const page = url.searchParams.get("page");
        const size = url.searchParams.get("size");
        calls.push({ page, size });
        return HttpResponse.json(page === "1"
          ? orderPage([order("CONFIRMED", secondOrderId)], 1, 1, 2)
          : orderPage([order()], 0, 1, 2));
      }),
    );

    const { user, router } = renderApp("/orders?size=1", member);
    expect(await screen.findByRole("link", { name: new RegExp(orderId) })).toBeVisible();
    expect(screen.queryByText(secondOrderId)).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Next page" }));
    expect(await screen.findByRole("link", { name: new RegExp(secondOrderId) })).toBeVisible();
    expect(screen.queryByRole("link", { name: new RegExp(orderId) })).not.toBeInTheDocument();
    expect(calls).toContainEqual({ page: "1", size: "1" });
    expect(router.state.location.search).toContain("page=1");
    expect(router.state.location.search).toContain("size=1");

    await user.click(screen.getByRole("button", { name: "Previous page" }));
    expect(await screen.findByRole("link", { name: new RegExp(orderId) })).toBeVisible();
    expect(screen.getByRole("button", { name: "Previous page" })).toBeDisabled();
  });

  it("does not mistake an out-of-range page for an empty order history", async () => {
    server.use(http.get("*/api/v1/orders", ({ request }) => {
      const page = new URL(request.url).searchParams.get("page");
      return HttpResponse.json(page === "1"
        ? orderPage([order("CONFIRMED", secondOrderId)], 1, 1, 2)
        : orderPage([], 4, 1, 2));
    }));

    const { user, router } = renderApp("/orders?page=4&size=1", member);

    expect(await screen.findByRole("heading", { name: "No orders on this page" })).toBeVisible();
    expect(screen.queryByRole("heading", { name: "No orders yet" })).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Previous page" }));
    expect(await screen.findByRole("link", { name: new RegExp(secondOrderId) })).toBeVisible();
    expect(router.state.location.search).toContain("page=1");
  });

  it("shows a retryable unavailable-service state and recovers on retry", async () => {
    let attempts = 0;
    server.use(
      http.get("*/api/v1/orders", () => {
        attempts += 1;
        return attempts === 1
          ? HttpResponse.json(problem(503, "SERVICE_UNAVAILABLE", "Service Unavailable"), { status: 503 })
          : HttpResponse.json(orderPage([order()]));
      }),
    );

    const { user } = renderApp("/orders", member);
    expect(await screen.findByRole("alert")).toHaveTextContent(/temporarily unavailable/i);
    await user.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("link", { name: new RegExp(orderId) })).toBeVisible();
    expect(attempts).toBe(2);
  });

  it("renders server snapshots and status history, and hides payment for confirmed orders", async () => {
    server.use(http.get(orderPath(), () => HttpResponse.json(order())));

    renderApp(`/orders/${orderId}`, member);

    expect(await screen.findByRole("heading", { name: "Order details" })).toBeVisible();
    expect(screen.getByText("Order Snapshot Recipient")).toBeVisible();
    expect(screen.getByText("12 Paper Lane")).toBeVisible();
    expect(screen.getByText("The Lantern Archive")).toBeVisible();
    expect(screen.getByRole("region", { name: "Order status history" })).toBeVisible();
    expect(screen.getAllByText("Payment pending").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Confirmed").length).toBeGreaterThan(0);
    expect(screen.queryByRole("button", { name: "Resume payment" })).not.toBeInTheDocument();
  });

  it("uses the same not-found view for a missing or non-owned order", async () => {
    server.use(
      http.get(orderPath(), () => HttpResponse.json(
        problem(404, "NOT_FOUND", "Not Found"),
        { status: 404 },
      )),
    );

    renderApp(`/orders/${orderId}`, member);

    expect(await screen.findByRole("heading", { name: "Order not found" })).toBeVisible();
    expect(screen.queryByText("Order Snapshot Recipient")).not.toBeInTheDocument();
  });

  it("refreshes pending-payment eligibility before navigating and never submits automatically", async () => {
    let reads = 0;
    let paymentSubmissions = 0;
    server.use(
      http.get(orderPath(), () => {
        reads += 1;
        return HttpResponse.json(reads === 1 ? order("PENDING_PAYMENT") : order("CONFIRMED"));
      }),
      http.post(`*/api/v1/orders/${orderId}/payments`, () => {
        paymentSubmissions += 1;
        return HttpResponse.json({});
      }),
    );

    const { user, router } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Resume payment" }));

    await waitFor(() => expect(reads).toBeGreaterThanOrEqual(2));
    expect(router.state.location.pathname).toBe(`/orders/${orderId}`);
    expect(screen.getByText("Current status:")).toHaveTextContent("Confirmed");
    expect(paymentSubmissions).toBe(0);
  });

  it("allows explicit recovery only while the refreshed server order remains pending", async () => {
    let reads = 0;
    let paymentSubmissions = 0;
    server.use(
      http.get(orderPath(), () => {
        reads += 1;
        return HttpResponse.json(order("PENDING_PAYMENT"));
      }),
      http.post(`*/api/v1/orders/${orderId}/payments`, () => {
        paymentSubmissions += 1;
        return HttpResponse.json({});
      }),
    );

    const { user, router } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Resume payment" }));

    expect(await screen.findByRole("button", { name: "Complete simulated payment" })).toBeVisible();
    expect(router.state.location.pathname).toBe(`/orders/${orderId}/payment`);
    expect(reads).toBeGreaterThanOrEqual(2);
    expect(paymentSubmissions).toBe(0);
  });

  it("does not offer payment resumption for expired orders", async () => {
    server.use(http.get(orderPath(), () => HttpResponse.json(order("EXPIRED"))));

    renderApp(`/orders/${orderId}`, member);

    expect((await screen.findAllByText("Payment window expired")).length).toBeGreaterThan(0);
    expect(screen.queryByRole("button", { name: "Resume payment" })).not.toBeInTheDocument();
  });
});
