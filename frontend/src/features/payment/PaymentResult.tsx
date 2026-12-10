import type { components } from "../../shared/api/schema";

type PaymentResultData = components["schemas"]["PaymentResult"];

export function PaymentResult({ result }: { result: PaymentResultData }) {
  return <p role="status">{paymentStatusText(result)}</p>;
}

function paymentStatusText(result: PaymentResultData): string {
  switch (result.status) {
    case "SUCCEEDED":
      return "Payment successful; the server confirmed your order.";
    case "NOT_REQUIRED":
      return "No payment was required.";
    case "DECLINED":
      return "Payment declined. You can start a new payment attempt.";
    case "PROCESSING":
      return "Payment is still processing. Check the status using the same payment attempt.";
    case "EXPIRED":
      return "This order has expired.";
    case "COMPENSATION_PENDING":
      return "Payment compensation is in progress. Check the status using the same payment attempt.";
    case "COMPENSATED":
      return "Payment was compensated; the order is not confirmed.";
  }
}
