import { act, screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, describe, expect, it } from "vitest";
import type { components } from "../../shared/api/schema";
import { problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";
import { SESSION_EXPIRED_EVENT } from "../../shared/api/client";
import { orderKeys } from "./ordersApi";

type Order = components["schemas"]["Order"];
type OrderCancellation = components["schemas"]["OrderCancellation"];
type OrderReturn = components["schemas"]["OrderReturn"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const orderId = "80000000-0000-4000-8000-000000000001";
const formatId = "60000000-0000-4000-8000-000000000002";
const orderPath = `*/api/v1/orders/${orderId}`;
const cancellationPath = `*/api/v1/orders/${orderId}/cancellation`;
const returnsPath = `*/api/v1/orders/${orderId}/returns`;
const cancellation: OrderCancellation = {
  orderId,
  status: "CANCELLED",
  acceptedAt: "2026-12-10T10:00:00Z",
  refundStatus: "PENDING",
  refundAmount: 1088,
  currencyCode: "INR",
};
const returnRecord: OrderReturn = {
  id: "70000000-0000-4000-8000-000000000001",
  orderId,
  reason: "DEFECTIVE",
  status: "REQUESTED",
  requestedAt: "2026-12-10T10:00:00Z",
  lines: [{ bookFormatId: formatId, requestedQuantity: 1 }],
  returnShipmentStatus: "INSTRUCTIONS_ISSUED",
  returnShipmentInstructions: "Pack the item securely and use the local return address.",
  refundStatus: "PENDING",
  cashRefundAmount: null,
  pointsRecredited: null,
};

function order(status: Order["status"] = "CONFIRMED", overrides: Partial<Order> = {}): Order {
  const timestamp = "2026-12-09T10:00:00Z";
  return {
    id: orderId,
    placedAt: timestamp,
    expiresAt: "2026-12-09T11:00:00Z",
    confirmedAt: timestamp,
    status,
    estimatedDeliveryDate: "2026-12-15",
    items: [{
      bookFormatId: formatId,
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
    ...overrides,
  };
}

function renderReturnProgress(orderReturn: OrderReturn) {
  server.use(
    http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
    http.get(returnsPath, () => HttpResponse.json({ items: [orderReturn] })),
  );
  return renderApp(`/orders/${orderId}`, member);
}

afterEach(() => {
  localStorage.clear();
});

describe("customer order lifecycle", () => {
  it("requires explicit cancellation confirmation and shows the server's separate refund outcome", async () => {
    let accepted = false;
    let postedBody = "not-called";
    let savedAtSubmission = "";
    server.use(
      http.get(orderPath, () => HttpResponse.json(order(accepted ? "CANCELLED" : "CONFIRMED"))),
      http.get(cancellationPath, () => accepted
        ? HttpResponse.json(cancellation)
        : HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 })),
      http.post(cancellationPath, async ({ request }) => {
        postedBody = await request.text();
        savedAtSubmission = localStorage.getItem("bookworm.recovery.v1") ?? "";
        accepted = true;
        return HttpResponse.json(cancellation);
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Cancel order" }));
    expect(await screen.findByText("Are you sure you want to cancel this order?")).toBeVisible();
    expect(screen.queryByText(/Cancellation accepted/)).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Confirm cancellation" }));

    expect(await screen.findByText(/Cancellation accepted on/)).toBeVisible();
    expect(screen.getByText("Refund status: Refund pending")).toBeVisible();
    expect(screen.getByText(/Refund amount:/)).toBeVisible();
    expect(postedBody).toBe("");
    const savedOperation = JSON.parse(savedAtSubmission) as {
      operations: Array<{ kind: string; key: string; orderId: string }>;
    };
    expect(savedOperation.operations).toHaveLength(1);
    expect(savedOperation.operations[0]).toMatchObject({ kind: "cancel-order", orderId });
    expect(savedAtSubmission).not.toContain("Order Snapshot Recipient");
    expect(savedAtSubmission).not.toContain("addressLine1");
    expect(savedAtSubmission).not.toContain("refundAmount");
    expect(screen.getByText("Order Snapshot Recipient")).toBeVisible();
    expect(screen.getByText("The Lantern Archive")).toBeVisible();
  });

  it("blocks duplicate cancellation submissions while the first request is pending", async () => {
    let requestCount = 0;
    let accepted = false;
    let resolvePost: (() => void) | undefined;
    const postGate = new Promise<void>((resolve) => {
      resolvePost = resolve;
    });
    server.use(
      http.get(orderPath, () => HttpResponse.json(order())),
      http.get(cancellationPath, () => accepted
        ? HttpResponse.json(cancellation)
        : HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 })),
      http.post(cancellationPath, async () => {
        requestCount += 1;
        await postGate;
        accepted = true;
        return HttpResponse.json(cancellation);
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Cancel order" }));
    await user.click(screen.getByRole("button", { name: "Confirm cancellation" }));

    const submittingButton = await screen.findByRole("button", { name: "Submitting cancellation…" });
    await user.click(submittingButton);
    expect(submittingButton).toBeDisabled();
    expect(screen.queryByText(/result has not yet been confirmed/i)).not.toBeInTheDocument();
    expect(requestCount).toBe(1);

    resolvePost?.();
    expect(await screen.findByText(/Cancellation accepted on/)).toBeVisible();
    expect(requestCount).toBe(1);
  });

  it.each([
    ["NOT_REQUIRED", "No refund required"],
    ["PENDING", "Refund pending"],
    ["PROCESSING", "Refund processing"],
    ["UNKNOWN", "Refund outcome not confirmed"],
    ["FAILED", "Refund failed"],
    ["SUCCEEDED", "Refund completed"],
  ] as const)("renders cancellation refund state %s separately", async (refundStatus, label) => {
    server.use(
      http.get(orderPath, () => HttpResponse.json(order("CANCELLED"))),
      http.get(cancellationPath, () =>
        HttpResponse.json({ ...cancellation, refundStatus })),
    );

    renderApp(`/orders/${orderId}`, member);

    expect(await screen.findByText(`Refund status: ${label}`)).toBeVisible();
  });

  it("reconciles an uncertain cancellation and retries only with the saved key", async () => {
    let postCount = 0;
    const sentKeys: string[] = [];
    server.use(
      http.get(orderPath, () => HttpResponse.json(order())),
      http.get(cancellationPath, () => postCount > 1
        ? HttpResponse.json(cancellation)
        : HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 })),
      http.post(cancellationPath, ({ request }) => {
        sentKeys.push(request.headers.get("Idempotency-Key") ?? "");
        postCount += 1;
        return postCount === 1 ? HttpResponse.error() : HttpResponse.json(cancellation);
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Cancel order" }));
    await user.click(screen.getByRole("button", { name: "Confirm cancellation" }));

    expect(await screen.findByText(/result has not yet been confirmed/i)).toBeVisible();
    const savedAfterFailure = localStorage.getItem("bookworm.recovery.v1");
    expect(savedAfterFailure).toContain('"kind":"cancel-order"');
    expect(screen.queryByText(/Cancellation accepted/)).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Check status and retry cancellation" }));

    expect(await screen.findByText(/Cancellation accepted on/)).toBeVisible();
    expect(sentKeys).toHaveLength(2);
    expect(sentKeys[0]).toMatch(/^".+"$/);
    expect(sentKeys[1]).toBe(sentKeys[0]);
    await waitFor(() => expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull());
  });

  it("clears a definitively rejected cancellation without showing success", async () => {
    server.use(
      http.get(orderPath, () => HttpResponse.json(order())),
      http.get(cancellationPath, () =>
        HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 })),
      http.post(cancellationPath, () =>
        HttpResponse.json(
          problem(409, "RESOURCE_CONFLICT", "Conflict"),
          { status: 409 },
        )),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("button", { name: "Cancel order" }));
    await user.click(screen.getByRole("button", { name: "Confirm cancellation" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(/conflicts with the current state/i);
    expect(screen.queryByText(/Cancellation accepted/)).not.toBeInTheDocument();
    expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
    expect(await screen.findByRole("button", { name: "Cancel order" })).toBeVisible();
  });

  it("keeps keyboard focus on each cancellation step that replaces the activated control", async () => {
    let accepted = false;
    let postCount = 0;
    server.use(
      http.get(orderPath, () => HttpResponse.json(order(accepted ? "CANCELLED" : "CONFIRMED"))),
      http.get(cancellationPath, () => accepted
        ? HttpResponse.json(cancellation)
        : HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 })),
      http.post(cancellationPath, () => {
        postCount += 1;
        accepted = true;
        return HttpResponse.json(cancellation);
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    const cancelButton = await screen.findByRole("button", { name: "Cancel order" });
    await waitFor(() => expect(cancelButton).toBeEnabled());
    cancelButton.focus();
    await user.keyboard("{Enter}");
    await waitFor(() => expect(screen.getByText("Are you sure you want to cancel this order?")).toHaveFocus());
    await user.tab();
    expect(screen.getByRole("button", { name: "Confirm cancellation" })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole("button", { name: "Keep this order" })).toHaveFocus();
    await user.keyboard("{Enter}");
    await waitFor(() => expect(screen.getByRole("button", { name: "Cancel order" })).toHaveFocus());
    expect(postCount).toBe(0);

    await user.keyboard("{Enter}");
    await waitFor(() => expect(screen.getByText("Are you sure you want to cancel this order?")).toHaveFocus());
    await user.tab();
    await user.keyboard("{Enter}");

    expect(await screen.findByText(/Cancellation accepted on/)).toBeVisible();
    await waitFor(() => expect(screen.getByRole("heading", { name: "Cancellation and refund" })).toHaveFocus());
    expect(postCount).toBe(1);
  });

  it.each([
    ["DAMAGED", "Damaged"],
    ["DEFECTIVE", "Defective"],
    ["INCORRECT", "Incorrect item"],
  ] as const)("reviews a bounded physical return for reason %s", async (reason, label) => {
    let created = false;
    let body: unknown;
    let savedAtSubmission = "";
    const submittedReturn = { ...returnRecord, reason };
    server.use(
      http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
      http.get(returnsPath, () =>
        HttpResponse.json({ items: created ? [submittedReturn] : [] })),
      http.post(returnsPath, async ({ request }) => {
        body = await request.json();
        savedAtSubmission = localStorage.getItem("bookworm.recovery.v1") ?? "";
        created = true;
        return HttpResponse.json(submittedReturn, { status: 201 });
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    expect(await screen.findByRole("heading", { name: "Returns and refund progress" })).toBeVisible();
    await user.click(await screen.findByRole("radio", { name: label }));
    const quantity = screen.getByRole("spinbutton", { name: /The Lantern Archive/ });
    await user.clear(quantity);
    await user.type(quantity, "1");
    await user.click(screen.getByRole("button", { name: "Review return request" }));

    expect(await screen.findByRole("heading", { name: "Review your return request" })).toBeVisible();
    expect(screen.getByText(`Reason: ${label}`)).toBeVisible();
    expect(screen.getByText("The Lantern Archive — quantity 1")).toBeVisible();
    expect(body).toBeUndefined();

    await user.click(screen.getByRole("button", { name: "Submit return request" }));

    expect(await screen.findByText("Return status: Return requested")).toBeVisible();
    expect(screen.getByText("Return shipment: Instructions issued")).toBeVisible();
    expect(screen.getByText("Refund status: Refund pending")).toBeVisible();
    expect(screen.getByText(/Pack the item securely/)).toBeVisible();
    expect(screen.queryByText(/Cash refund:/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Points to be credited:/)).not.toBeInTheDocument();
    expect(body).toEqual({
      reason,
      lines: [{ bookFormatId: formatId, quantity: 1 }],
    });
    expect(savedAtSubmission).toContain('"kind":"request-return"');
    expect(savedAtSubmission).toContain(`"reason":"${reason}"`);
    expect(savedAtSubmission).not.toContain("returnShipmentInstructions");
    expect(screen.getByText("Order Snapshot Recipient")).toBeVisible();
    expect(screen.getByText("The Lantern Archive")).toBeVisible();
    await waitFor(() => expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull());
  });

  it.each([
    ["more than the remaining quantity", "3"],
    ["a fractional quantity", "1.5"],
  ])("does not review or submit %s", async (_case, value) => {
    let postCount = 0;
    server.use(
      http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
      http.get(returnsPath, () => HttpResponse.json({ items: [] })),
      http.post(returnsPath, () => {
        postCount += 1;
        return HttpResponse.json(returnRecord, { status: 201 });
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    const quantity = await screen.findByRole("spinbutton", { name: /The Lantern Archive \(maximum 2\)/ });
    await user.clear(quantity);
    await user.type(quantity, value);
    await user.click(screen.getByRole("button", { name: "Review return request" }));

    expect(quantity).toBeInvalid();
    expect(screen.queryByRole("heading", { name: "Review your return request" })).not.toBeInTheDocument();
    expect(postCount).toBe(0);
  });

  it("keeps a pending return in review, then reconciles its uncertain outcome with the same key", async () => {
    let created = false;
    const sentKeys: string[] = [];
    let releaseFirstPost: (() => void) | undefined;
    const firstPostGate = new Promise<void>((resolve) => {
      releaseFirstPost = resolve;
    });
    server.use(
      http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
      http.get(returnsPath, () => HttpResponse.json({ items: created ? [returnRecord] : [] })),
      http.post(returnsPath, async ({ request }) => {
        sentKeys.push(request.headers.get("Idempotency-Key") ?? "");
        if (sentKeys.length === 1) {
          await firstPostGate;
          return HttpResponse.error();
        }
        created = true;
        return HttpResponse.json(returnRecord, { status: 201 });
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    await user.click(await screen.findByRole("radio", { name: "Defective" }));
    const quantity = screen.getByRole("spinbutton", { name: /The Lantern Archive/ });
    await user.clear(quantity);
    await user.type(quantity, "1");
    await user.click(screen.getByRole("button", { name: "Review return request" }));
    await user.click(await screen.findByRole("button", { name: "Submit return request" }));

    expect(await screen.findByRole("button", { name: "Submitting return request…" })).toBeDisabled();
    expect(screen.queryByText(/request has not yet been confirmed/i)).not.toBeInTheDocument();

    releaseFirstPost?.();

    expect(await screen.findByText(/request has not yet been confirmed/i)).toBeVisible();
    expect(localStorage.getItem("bookworm.recovery.v1")).toContain('"kind":"request-return"');
    expect(screen.queryByText("Return status: Return requested")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Check status and retry return request" }));

    expect(await screen.findByText("Return status: Return requested")).toBeVisible();
    expect(sentKeys).toHaveLength(2);
    expect(sentKeys[0]).toMatch(/^".+"$/);
    expect(sentKeys[1]).toBe(sentKeys[0]);
    await waitFor(() => expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull());
  });

  it("keeps keyboard focus on each return step that replaces the activated control", async () => {
    let created = false;
    server.use(
      http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
      http.get(returnsPath, () => HttpResponse.json({ items: created ? [returnRecord] : [] })),
      http.post(returnsPath, () => {
        created = true;
        return HttpResponse.json(returnRecord, { status: 201 });
      }),
    );

    const { user } = renderApp(`/orders/${orderId}`, member);
    const quantity = await screen.findByRole("spinbutton", { name: /The Lantern Archive/ });
    await user.clear(quantity);
    await user.type(quantity, "1");
    screen.getByRole("button", { name: "Review return request" }).focus();
    await user.keyboard("{Enter}");
    await waitFor(() => expect(screen.getByRole("heading", { name: "Review your return request" })).toHaveFocus());
    await user.tab();
    expect(screen.getByRole("button", { name: "Submit return request" })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole("button", { name: "Edit return request" })).toHaveFocus();
    await user.keyboard("{Enter}");
    await waitFor(() => expect(screen.getByRole("button", { name: "Review return request" })).toHaveFocus());
    expect(screen.getByRole("spinbutton", { name: /The Lantern Archive/ })).toHaveValue(1);

    await user.keyboard("{Enter}");
    await waitFor(() => expect(screen.getByRole("heading", { name: "Review your return request" })).toHaveFocus());
    await user.tab();
    await user.keyboard("{Enter}");

    expect(await screen.findByText("Return status: Return requested")).toBeVisible();
    await waitFor(() => expect(screen.getByRole("heading", { name: "Returns and refund progress" })).toHaveFocus());
  });

  it.each(["success", "network failure"] as const)(
    "does not reconcile or restore private state after session expiry during return %s",
    async (outcome) => {
      let releasePost!: () => void;
      const gate = new Promise<void>((resolve) => { releasePost = resolve; });
      let postStarted = false;
      let reads = 0;
      server.use(
        http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
        http.get(returnsPath, () => {
          reads += 1;
          return HttpResponse.json({ items: [] });
        }),
        http.post(returnsPath, async () => {
          postStarted = true;
          await gate;
          return outcome === "success" ? HttpResponse.json(returnRecord, { status: 201 }) : HttpResponse.error();
        }),
      );
      const { user, queryClient } = renderApp(`/orders/${orderId}`, member);
      const quantity = await screen.findByRole("spinbutton", { name: /The Lantern Archive/ });
      await user.clear(quantity);
      await user.type(quantity, "1");
      await user.click(screen.getByRole("button", { name: "Review return request" }));
      await user.click(screen.getByRole("button", { name: "Submit return request" }));
      await waitFor(() => expect(postStarted).toBe(true));
      expect(localStorage.getItem("bookworm.recovery.v1")).toContain("request-return");

      act(() => { window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT)); });
      expect(await screen.findByRole("heading", { name: "Sign in to view your order" })).toBeVisible();
      await waitFor(() => expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull());
      const readsBeforeResponse = reads;
      await act(async () => { releasePost(); });
      await waitFor(() => expect(queryClient.isMutating()).toBe(0));

      expect(queryClient.getQueryCache().findAll({ queryKey: orderKeys.all(member.id) })).toEqual([]);
      expect(reads).toBe(readsBeforeResponse);
      expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
      expect(screen.queryByText("Order Snapshot Recipient")).not.toBeInTheDocument();
    },
  );

  it("leaves cumulative eligibility to the service for a delivered mixed order with prior returns", async () => {
    const delivered = order("DELIVERED");
    delivered.items.push({
      ...delivered.items[0], bookFormatId: "60000000-0000-4000-8000-000000000003",
      title: "Digital companion", deliveryClass: "DIGITAL", format: "EBOOK",
    });
    let submitted: unknown;
    server.use(
      http.get(orderPath, () => HttpResponse.json(delivered)),
      http.get(returnsPath, () => HttpResponse.json({ items: [returnRecord] })),
      http.post(returnsPath, async ({ request }) => {
        submitted = await request.json();
        return HttpResponse.json(problem(409, "RESOURCE_CONFLICT", "Conflict"), { status: 409 });
      }),
    );
    const { user } = renderApp(`/orders/${orderId}`, member);
    const quantity = await screen.findByRole("spinbutton", { name: /The Lantern Archive \(maximum 2\)/ });
    expect(screen.getAllByRole("spinbutton")).toHaveLength(1);
    await user.clear(quantity);
    await user.type(quantity, "2");
    await user.click(screen.getByRole("button", { name: "Review return request" }));
    await user.click(screen.getByRole("button", { name: "Submit return request" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(/conflicts with the current state/i);
    expect(submitted).toEqual({ reason: "DAMAGED", lines: [{ bookFormatId: formatId, quantity: 2 }] });
    expect(screen.getAllByText("Return status: Return requested")).toHaveLength(1);
    expect(screen.getByText("Order Snapshot Recipient")).toBeVisible();
    expect(screen.getByText("Digital companion")).toBeVisible();
    expect(localStorage.getItem("bookworm.recovery.v1")).toBeNull();
  });

  it("refreshes return progress without submitting or discarding the review", async () => {
    let refunded = false;
    let posts = 0;
    server.use(
      http.get(orderPath, () => HttpResponse.json(order("DELIVERED"))),
      http.get(returnsPath, () => HttpResponse.json({
        items: [{ ...returnRecord, refundStatus: refunded ? "SUCCEEDED" : "PENDING" }],
      })),
      http.post(returnsPath, () => { posts += 1; return HttpResponse.json(returnRecord); }),
    );
    const { user } = renderApp(`/orders/${orderId}`, member);
    const quantity = await screen.findByRole("spinbutton", { name: /The Lantern Archive/ });
    await user.clear(quantity);
    await user.type(quantity, "1");
    await user.click(screen.getByRole("button", { name: "Review return request" }));
    expect(screen.getByText("Refund status: Refund pending")).toBeVisible();
    refunded = true;
    const refresh = screen.getByRole("button", { name: "Refresh order progress" });
    refresh.focus();
    await user.keyboard("{Enter}");

    expect(await screen.findByText("Refund status: Refund completed")).toBeVisible();
    expect(screen.getByRole("heading", { name: "Review your return request" })).toBeVisible();
    expect(screen.getByText("The Lantern Archive — quantity 1")).toBeVisible();
    expect(screen.getByText("Order Snapshot Recipient")).toBeVisible();
    expect(posts).toBe(0);
  });

  it("refreshes order and cancellation state and exposes a failed progress refresh", async () => {
    let refreshed = false;
    let unavailable = false;
    server.use(
      http.get(orderPath, () => HttpResponse.json(order(refreshed ? "CANCELLED" : "CONFIRMED"))),
      http.get(cancellationPath, () => unavailable
        ? HttpResponse.json(problem(503, "SERVICE_UNAVAILABLE", "Service unavailable"), { status: 503 })
        : refreshed ? HttpResponse.json({ ...cancellation, refundStatus: "SUCCEEDED" })
          : HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 })),
    );
    const { user } = renderApp(`/orders/${orderId}`, member);
    await screen.findByRole("button", { name: "Cancel order" });
    refreshed = true;
    await user.click(screen.getByRole("button", { name: "Refresh order progress" }));
    expect(await screen.findByText("Refund status: Refund completed")).toBeVisible();
    expect(screen.getByText("Current status:")).toHaveTextContent("Cancelled");

    unavailable = true;
    await user.click(screen.getByRole("button", { name: "Refresh order progress" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(/temporarily unavailable/i);
    expect(screen.getByText("Order Snapshot Recipient")).toBeVisible();
  });

  it.each([
    ["REQUESTED", "Return requested"],
    ["IN_TRANSIT", "Return in transit"],
    ["RECEIVED", "Return received"],
    ["ACCEPTED", "Return accepted"],
    ["REJECTED", "Return not accepted"],
    ["REFUND_PENDING", "Refund pending"],
    ["REFUNDED", "Refund completed"],
  ] as const)("renders return state %s", async (status, label) => {
    renderReturnProgress({ ...returnRecord, status });
    expect(await screen.findByText(`Return status: ${label}`)).toBeVisible();
  });

  it.each([
    ["INSTRUCTIONS_ISSUED", "Instructions issued"],
    ["IN_TRANSIT", "Return in transit"],
    ["RECEIVED", "Return received"],
    ["CLOSED", "Return shipment closed"],
  ] as const)("renders return shipment state %s", async (returnShipmentStatus, label) => {
    renderReturnProgress({ ...returnRecord, returnShipmentStatus });
    expect(await screen.findByText(`Return shipment: ${label}`)).toBeVisible();
  });

  it.each([
    ["NOT_STARTED", "Refund not started"],
    ["NOT_REQUIRED", "No refund required"],
    ["PENDING", "Refund pending"],
    ["PROCESSING", "Refund processing"],
    ["UNKNOWN", "Refund outcome not confirmed"],
    ["FAILED", "Refund failed"],
    ["SUCCEEDED", "Refund completed"],
  ] as const)("renders return refund state %s", async (refundStatus, label) => {
    renderReturnProgress({ ...returnRecord, refundStatus });
    expect(await screen.findByText(`Refund status: ${label}`)).toBeVisible();
  });

  it.each([
    ["PENDING_PAYMENT", "Payment pending"],
    ["CONFIRMED", "Confirmed"],
    ["EXPIRED", "Payment window expired"],
    ["SHIPPED", "Shipped"],
    ["DELIVERED", "Delivered"],
    ["CANCELLED", "Cancelled"],
  ] as const)("renders order state %s in the detail view", async (status, label) => {
    server.use(http.get(orderPath, () => HttpResponse.json(order(status))));

    renderApp(`/orders/${orderId}`, member);

    const currentStatus = await screen.findByText("Current status:");
    expect(currentStatus).toHaveTextContent(label);
    expect(await screen.findByRole("heading", { name: "Order status history" })).toBeVisible();
    expect(screen.getByText(/Approximate delivery:/)).toHaveTextContent("estimate, not a guarantee");
  });

  it("does not invent delivery dates or expose digital items to return selection", async () => {
    const digitalOrder = order("CONFIRMED", {
      estimatedDeliveryDate: undefined,
      items: order().items.map((item) => ({ ...item, deliveryClass: "DIGITAL" })),
    });
    server.use(http.get(orderPath, () => HttpResponse.json(digitalOrder)));

    renderApp(`/orders/${orderId}`, member);

    expect(await screen.findByText("Current status:")).toHaveTextContent("Confirmed");
    expect(screen.queryByText(/Approximate delivery:/)).not.toBeInTheDocument();
    expect(screen.queryByRole("spinbutton")).not.toBeInTheDocument();
    expect(screen.queryByText(/carrier|tracking/i)).not.toBeInTheDocument();
  });
});
