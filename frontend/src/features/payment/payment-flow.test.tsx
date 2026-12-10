import { fireEvent, screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { components } from "../../shared/api/schema";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

type Order = components["schemas"]["Order"];
type PaymentResult = components["schemas"]["PaymentResult"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const orderId = "80000000-0000-4000-8000-000000000001";
const paymentPath = `*/api/v1/orders/${orderId}/payments`;

function order(payable = 564, status: Order["status"] = "PENDING_PAYMENT"): Order {
  const timestamp = "2026-12-09T10:00:00Z";
  const zero = payable === 0;
  return {
    id: orderId,
    placedAt: timestamp,
    expiresAt: "2026-12-09T11:00:00Z",
    status,
    items: [{
      bookFormatId: zero
        ? "4e2e0000-0000-4000-8000-000000000004"
        : "60000000-0000-4000-8000-000000000002",
      title: zero ? "E2E Zero Payable Book" : "The Lantern Archive",
      format: zero ? "EBOOK" : "PAPERBACK",
      deliveryClass: zero ? "DIGITAL" : "PHYSICAL",
      quantity: 1,
      unitPrice: zero ? 0 : 499,
      lineTotal: zero ? 0 : 499,
    }],
    totals: {
      subtotal: zero ? 0 : 499,
      tax: zero ? 0 : 25,
      delivery: zero ? 0 : 40,
      couponDiscount: 0,
      pointsValue: 0,
      payable,
    },
    currency: "INR",
    statusHistory: [{ status, changedAt: timestamp }],
  };
}

function result(
  status: PaymentResult["status"],
  payable = 564,
  orderStatus: Order["status"] = status === "SUCCEEDED" || status === "NOT_REQUIRED" ? "CONFIRMED" : "PENDING_PAYMENT",
): PaymentResult {
  return {
    status,
    submissionId: "90000000-0000-4000-8000-000000000001",
    amount: payable,
    currency: "INR",
    order: order(payable, orderStatus),
    ...(payable > 0 ? {
      method: "UPI" as const,
      paymentAttemptId: "90000000-0000-4000-8000-000000000002",
    } : {}),
  };
}

function installOrder(orderResponse = order()) {
  let currentOrder = orderResponse;
  server.use(
    http.get(`*/api/v1/orders/${orderId}`, () => HttpResponse.json(currentOrder)),
  );
  return { setOrder(next: Order) { currentOrder = next; } };
}

afterEach(() => {
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("mock payment and order outcome", () => {
  it("submits a simulated payment with a quoted key and transient token, then confirms only the server result", async () => {
    const orders = installOrder();
    let submitted: { body: unknown; key: string | null; storage: string | null } | undefined;
    let submissions = 0;
    server.use(http.post(paymentPath, async ({ request }) => {
      submissions += 1;
      submitted = {
        body: await request.json(),
        key: request.headers.get("Idempotency-Key"),
        storage: localStorage.getItem("bookworm.recovery.v1"),
      };
      const paymentResult = result("SUCCEEDED");
      orders.setOrder(paymentResult.order);
      return HttpResponse.json(paymentResult, { status: 200 });
    }));

    const { router } = renderApp(`/orders/${orderId}/payment`, member);
    await screen.findByRole("tab", { name: "UPI" });
    expect(screen.queryByLabelText(/card number|cvv|expiry|bank credentials|wallet credentials/i)).not.toBeInTheDocument();

    fireEvent.keyDown(screen.getByRole("tab", { name: "UPI" }), { key: "ArrowRight" });
    expect(screen.getByRole("tab", { name: "External wallet" })).toHaveAttribute("aria-selected", "true");
    fireEvent.keyDown(screen.getByRole("tab", { name: "External wallet" }), { key: "ArrowLeft" });
    expect(screen.getByRole("tab", { name: "UPI" })).toHaveAttribute("aria-selected", "true");
    fireEvent.click(screen.getByRole("button", { name: "Complete simulated payment" }));

    expect(await screen.findByRole("heading", { name: "Order confirmed" })).toBeVisible();
    expect(router.state.location.pathname).toBe(`/orders/${orderId}/confirmation`);
    expect(submitted?.body).toEqual({ method: "UPI", token: "tok_success" });
    expect(submitted?.key).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(submitted?.storage).not.toContain("tok_success");
    expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
    expect(screen.getByText(/The Lantern Archive/)).toBeVisible();
    expect(submissions).toBe(1);
  });

  it("completes zero-payable orders with a bodyless request and no method or mock outcome", async () => {
    const orders = installOrder(order(0));
    let body = "not-called";
    let savedBeforeSend: string | null = null;
    let key: string | null = null;
    server.use(http.post(paymentPath, async ({ request }) => {
      body = await request.text();
      savedBeforeSend = localStorage.getItem("bookworm.recovery.v1");
      key = request.headers.get("Idempotency-Key");
      const paymentResult = result("NOT_REQUIRED", 0);
      orders.setOrder(paymentResult.order);
      return HttpResponse.json(paymentResult, { status: 200 });
    }));

    const { router } = renderApp(`/orders/${orderId}/payment`, member);
    expect(await screen.findByText("No payment is due for this order.")).toBeVisible();
    expect(screen.queryByRole("tablist", { name: "Payment method" })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Complete order without payment" }));

    expect(await screen.findByRole("heading", { name: "Order confirmed" })).toBeVisible();
    expect(router.state.location.pathname).toBe(`/orders/${orderId}/confirmation`);
    expect(body).toBe("");
    expect(key).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(savedBeforeSend).toContain('"notRequired":true');
    expect(savedBeforeSend).not.toContain('"method"');
    expect(savedBeforeSend).not.toContain('"mockOutcome"');
    expect(screen.getByText("No payment was required.")).toBeVisible();
  });

  it("retries an interrupted payment with its original key and same mock instructions", async () => {
    const orders = installOrder();
    const sent: Array<{ body: unknown; key: string | null }> = [];
    server.use(http.post(paymentPath, async ({ request }) => {
      sent.push({
        body: await request.json(),
        key: request.headers.get("Idempotency-Key"),
      });
      if (sent.length === 1) {
        return HttpResponse.error();
      }
      const paymentResult = result("SUCCEEDED");
      orders.setOrder(paymentResult.order);
      return HttpResponse.json(paymentResult, { status: 200 });
    }));

    renderApp(`/orders/${orderId}/payment`, member);
    await screen.findByRole("tab", { name: "UPI" });
    fireEvent.click(screen.getByRole("button", { name: "Complete simulated payment" }));

    expect(await screen.findByText(/could not be reached/i)).toBeVisible();
    const saved = localStorage.getItem("bookworm.recovery.v1") ?? "";
    expect(saved).toContain('"kind":"payment"');
    expect(saved).not.toContain("tok_success");
    fireEvent.click(screen.getByRole("button", { name: "Retry same payment" }));

    await screen.findByRole("heading", { name: "Order confirmed" });
    await waitFor(() => expect(sent).toHaveLength(2));
    expect(sent[1]).toEqual(sent[0]);
  });

  it("maps an unknown mock outcome to its transient token and keeps the result unresolved", async () => {
    installOrder();
    let submitted: { body: unknown; storage: string | null } | undefined;
    server.use(http.post(paymentPath, async ({ request }) => {
      submitted = {
        body: await request.json(),
        storage: localStorage.getItem("bookworm.recovery.v1"),
      };
      return HttpResponse.json(result("PROCESSING"), { status: 202 });
    }));

    renderApp(`/orders/${orderId}/payment`, member);
    await screen.findByRole("tab", { name: "UPI" });
    fireEvent.click(screen.getByRole("tab", { name: "Unknown" }));
    fireEvent.click(screen.getByRole("button", { name: "Complete simulated payment" }));

    expect(await screen.findByRole("status")).toHaveTextContent("Payment is still processing");
    expect(submitted?.body).toEqual({ method: "UPI", token: "tok_unknown_before_processing" });
    expect(submitted?.storage).toContain('"mockOutcome":"unknown"');
    expect(submitted?.storage).not.toContain("tok_unknown_before_processing");
    expect(screen.queryByRole("heading", { name: "Order confirmed" })).not.toBeInTheDocument();
  });

  it.each([
    ["DECLINED", "Payment declined"],
    ["PROCESSING", "Payment is still processing"],
    ["EXPIRED", "This order has expired"],
    ["COMPENSATION_PENDING", "Payment compensation is in progress"],
    ["COMPENSATED", "Payment was compensated; the order is not confirmed"],
  ] as const)("does not announce %s as a successful order", async (status, message) => {
    installOrder();
    server.use(http.post(paymentPath, () => HttpResponse.json(result(status), {
      status: status === "PROCESSING" || status === "COMPENSATION_PENDING" ? 202 : 200,
    })));

    renderApp(`/orders/${orderId}/payment`, member);
    await screen.findByRole("tab", { name: "UPI" });
    fireEvent.click(screen.getByRole("button", { name: "Complete simulated payment" }));

    expect(await screen.findByRole("status")).toHaveTextContent(message);
    expect(screen.queryByRole("heading", { name: "Order confirmed" })).not.toBeInTheDocument();
    if (status === "DECLINED") {
      expect(screen.getByRole("button", { name: "Start a new payment attempt" })).toBeVisible();
    } else {
      expect(screen.queryByRole("button", { name: "Start a new payment attempt" })).not.toBeInTheDocument();
    }
    if (status === "PROCESSING" || status === "COMPENSATION_PENDING") {
      expect(screen.getByRole("button", { name: "Check payment status" })).toBeVisible();
    }
  });
});
