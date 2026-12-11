import { http, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import { cart } from "./fixtures";

export const server = setupServer(
  http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
  http.get("*/api/v1/orders/:orderId/cancellation", () =>
    HttpResponse.json({ title: "Not Found", status: 404 }, { status: 404 })),
  http.get("*/api/v1/orders/:orderId/returns", () => HttpResponse.json({ items: [] })),
);
