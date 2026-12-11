import { describe, expect, it } from "vitest";
import {
  orderStatusLabel,
  refundStatusLabel,
  returnShipmentStatusLabel,
  returnStatusLabel,
} from "./statusLabels";

describe("customer order status labels", () => {
  it("maps every order state to customer-readable text", () => {
    expect([
      orderStatusLabel("PENDING_PAYMENT"),
      orderStatusLabel("CONFIRMED"),
      orderStatusLabel("EXPIRED"),
      orderStatusLabel("SHIPPED"),
      orderStatusLabel("DELIVERED"),
      orderStatusLabel("CANCELLED"),
    ]).toEqual([
      "Payment pending",
      "Confirmed",
      "Payment window expired",
      "Shipped",
      "Delivered",
      "Cancelled",
    ]);
  });

  it("keeps return, return-shipment, and refund progress distinct", () => {
    expect([
      returnStatusLabel("REQUESTED"),
      returnStatusLabel("IN_TRANSIT"),
      returnStatusLabel("RECEIVED"),
      returnStatusLabel("ACCEPTED"),
      returnStatusLabel("REJECTED"),
      returnStatusLabel("REFUND_PENDING"),
      returnStatusLabel("REFUNDED"),
    ]).toEqual([
      "Return requested",
      "Return in transit",
      "Return received",
      "Return accepted",
      "Return not accepted",
      "Refund pending",
      "Refund completed",
    ]);
    expect([
      returnShipmentStatusLabel("INSTRUCTIONS_ISSUED"),
      returnShipmentStatusLabel("IN_TRANSIT"),
      returnShipmentStatusLabel("RECEIVED"),
      returnShipmentStatusLabel("CLOSED"),
    ]).toEqual([
      "Instructions issued",
      "Return in transit",
      "Return received",
      "Return shipment closed",
    ]);
    expect([
      refundStatusLabel("NOT_STARTED"),
      refundStatusLabel("NOT_REQUIRED"),
      refundStatusLabel("PENDING"),
      refundStatusLabel("PROCESSING"),
      refundStatusLabel("UNKNOWN"),
      refundStatusLabel("FAILED"),
      refundStatusLabel("SUCCEEDED"),
    ]).toEqual([
      "Refund not started",
      "No refund required",
      "Refund pending",
      "Refund processing",
      "Refund outcome not confirmed",
      "Refund failed",
      "Refund completed",
    ]);
  });
});
