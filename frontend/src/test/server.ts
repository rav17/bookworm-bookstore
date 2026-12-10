import { http, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import { cart } from "./fixtures";

export const server = setupServer(
  http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
);
