import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { RecoveryOperation } from "../../shared/api/recovery";
import type { components } from "../../shared/api/schema";

export { orderKeys, useMemberOrder } from "../orders/ordersApi";

type PaymentOperation = Extract<RecoveryOperation, { kind: "payment" }>;
type MockOutcome = Exclude<PaymentOperation, { notRequired: true }>["mockOutcome"];

const mockTokens: Record<MockOutcome, string> = {
  approved: "tok_success",
  declined: "tok_declined",
  processing: "tok_processing",
  unknown: "tok_unknown_before_processing",
};

export async function submitPayment(operation: PaymentOperation) {
  const params = {
    path: { orderId: operation.orderId },
    header: { "Idempotency-Key": `"${operation.key}"` },
  };
  if ("notRequired" in operation) {
    return requireApiData(await api.POST("/api/v1/orders/{orderId}/payments", { params }));
  }
  const body: components["schemas"]["PaymentRequest"] = {
    method: operation.method,
    token: mockTokens[operation.mockOutcome],
  };
  return requireApiData(await api.POST("/api/v1/orders/{orderId}/payments", { params, body }));
}
