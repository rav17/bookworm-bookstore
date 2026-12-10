import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { RecoveryOperation } from "../../shared/api/recovery";
import type { components } from "../../shared/api/schema";

export type BuyAgainOperation = Extract<RecoveryOperation, { kind: "buy-again" }>;

export async function submitBuyAgain(operation: BuyAgainOperation): Promise<components["schemas"]["Cart"]> {
  return requireApiData(await api.POST("/api/v1/orders/{orderId}/buy-again", {
    params: {
      path: { orderId: operation.orderId },
      header: { "Idempotency-Key": `"${operation.key}"` },
    },
  }));
}
