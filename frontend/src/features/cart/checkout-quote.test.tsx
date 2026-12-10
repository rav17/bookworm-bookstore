import { screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import type { components } from "../../shared/api/schema";
import { cart, cartLine, inr } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

type Address = components["schemas"]["DeliveryAddress"];
type Quote = components["schemas"]["CheckoutQuote"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const addressId = "70000000-0000-4000-8000-000000000001";

function address(): Address {
  return {
    id: addressId,
    recipientName: "Ravi Reader",
    contactPhone: "+919876543210",
    addressLine1: "12 Paper Lane",
    locality: "Pune",
    region: "Maharashtra",
    postalCode: "411001",
    countryCode: "IN",
    label: "Home",
    isDefault: true,
    createdAt: "2026-12-01T10:00:00Z",
    updatedAt: "2026-12-01T10:00:00Z",
  };
}

function quote(overrides: Partial<Quote> = {}): Quote {
  return {
    reviewToken: "a".repeat(64),
    items: [{
      bookFormatId: "60000000-0000-4000-8000-000000000002",
      title: "The Lantern Archive",
      format: "PAPERBACK",
      deliveryClass: "PHYSICAL",
      quantity: 1,
      unitPrice: 499,
      lineTotal: 499,
    }],
    totals: { subtotal: 499, tax: 25, delivery: 40, couponDiscount: 0, pointsValue: 0, payable: 564 },
    deliveryAddress: {
      recipientName: "Ravi Reader",
      contactPhone: "+919876543210",
      addressLine1: "12 Paper Lane",
      locality: "Pune",
      region: "Maharashtra",
      postalCode: "411001",
      countryCode: "IN",
    },
    deliveryEstimate: { estimatedDeliveryDate: "2026-12-15", approximate: true },
    currency: "INR",
    ...overrides,
  };
}

describe("checkout quote", () => {
  it("requires a saved address for physical items and shows the latest server quote as approximate", async () => {
    let quoteRequested = false;
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(cart([cartLine()]))),
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([address()])),
      http.get("*/api/v1/checkout/quote", ({ request }) => {
        quoteRequested = true;
        expect(new URL(request.url).searchParams.get("addressId")).toBe(addressId);
        return HttpResponse.json(quote());
      }),
    );

    renderApp("/checkout", member);

    expect(await screen.findByRole("heading", { name: "Review your checkout" })).toBeVisible();
    expect(await screen.findByText(/Estimated delivery \(approximate, not guaranteed\)/)).toBeVisible();
    expect(screen.getByText("₹564.00")).toBeVisible();
    await waitFor(() => expect(quoteRequested).toBe(true));
  });

  it("requests a digital-only quote without an address", async () => {
    let requestedAddressId: string | null = "not-requested";
    server.use(
      http.get("*/api/v1/cart", () =>
        HttpResponse.json(cart([cartLine({
          formatCode: "EBOOK",
          physical: false,
          unitPrice: inr(199),
          lineTotal: inr(199),
        })])),
      ),
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([])),
      http.get("*/api/v1/checkout/quote", ({ request }) => {
        requestedAddressId = new URL(request.url).searchParams.get("addressId");
        return HttpResponse.json(quote({
          items: [{
            bookFormatId: "60000000-0000-4000-8000-000000000001",
            title: "The Lantern Archive",
            format: "EBOOK",
            deliveryClass: "DIGITAL",
            quantity: 1,
            unitPrice: 199,
            lineTotal: 199,
          }],
          totals: { subtotal: 199, tax: 10, delivery: 0, couponDiscount: 0, pointsValue: 0, payable: 209 },
          deliveryAddress: undefined,
          deliveryEstimate: undefined,
        }));
      }),
    );

    renderApp("/checkout", member);

    expect(await screen.findByText("Digital-only basket — no delivery address is needed.")).toBeVisible();
    expect(await screen.findByText("₹209.00")).toBeVisible();
    await waitFor(() => expect(requestedAddressId).toBeNull());
    expect(screen.queryByText(/Estimated delivery/)).not.toBeInTheDocument();
  });

  it("does not fetch a physical quote until the member selects an owned address", async () => {
    let quoteRequests = 0;
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(cart([cartLine()]))),
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([])),
      http.get("*/api/v1/checkout/quote", () => {
        quoteRequests += 1;
        return HttpResponse.json(quote());
      }),
    );

    renderApp("/checkout", member);

    expect(await screen.findByText("Add a saved delivery address before reviewing physical items.")).toBeVisible();
    expect(quoteRequests).toBe(0);
  });
});
