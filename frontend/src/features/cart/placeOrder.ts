import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { RecoveryOperation } from "../../shared/api/recovery";

type PlaceOrderOperation = Extract<RecoveryOperation, { kind: "place-order" }>;

export async function submitPlaceOrder(operation: PlaceOrderOperation) {
  const body = operation.addressId
    ? { reviewToken: operation.reviewToken, addressId: operation.addressId }
    : { reviewToken: operation.reviewToken };
  return requireApiData(
    await api.POST("/api/v1/orders", {
      params: { header: { "Idempotency-Key": `"${operation.key}"` } },
      body,
    }),
  );
}
