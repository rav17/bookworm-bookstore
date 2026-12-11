import type { components } from "../../shared/api/schema";

type OrderStatus = components["schemas"]["Order"]["status"];
type ReturnStatus = components["schemas"]["OrderReturn"]["status"];
type ReturnShipmentStatus = NonNullable<components["schemas"]["OrderReturn"]["returnShipmentStatus"]>;
type RefundStatus =
  | components["schemas"]["OrderCancellation"]["refundStatus"]
  | components["schemas"]["OrderReturn"]["refundStatus"];

const orderLabels: Record<OrderStatus, string> = {
  PENDING_PAYMENT: "Payment pending",
  CONFIRMED: "Confirmed",
  EXPIRED: "Payment window expired",
  SHIPPED: "Shipped",
  DELIVERED: "Delivered",
  CANCELLED: "Cancelled",
};

const returnLabels: Record<ReturnStatus, string> = {
  REQUESTED: "Return requested",
  IN_TRANSIT: "Return in transit",
  RECEIVED: "Return received",
  ACCEPTED: "Return accepted",
  REJECTED: "Return not accepted",
  REFUND_PENDING: "Refund pending",
  REFUNDED: "Refund completed",
};

const returnShipmentLabels: Record<ReturnShipmentStatus, string> = {
  INSTRUCTIONS_ISSUED: "Instructions issued",
  IN_TRANSIT: "Return in transit",
  RECEIVED: "Return received",
  CLOSED: "Return shipment closed",
};

const refundLabels: Record<RefundStatus, string> = {
  NOT_STARTED: "Refund not started",
  NOT_REQUIRED: "No refund required",
  PENDING: "Refund pending",
  PROCESSING: "Refund processing",
  UNKNOWN: "Refund outcome not confirmed",
  FAILED: "Refund failed",
  SUCCEEDED: "Refund completed",
};

export function orderStatusLabel(status: OrderStatus): string {
  return orderLabels[status];
}

export function returnStatusLabel(status: ReturnStatus): string {
  return returnLabels[status];
}

export function returnShipmentStatusLabel(status: ReturnShipmentStatus): string {
  return returnShipmentLabels[status];
}

export function refundStatusLabel(status: RefundStatus): string {
  return refundLabels[status];
}
