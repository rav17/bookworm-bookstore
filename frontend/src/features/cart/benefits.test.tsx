import { fireEvent, screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { cart, cartLine, inr, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };

describe("basket benefit previews", () => {
  it("invites guests to sign in and does not offer benefit submission", async () => {
    server.use(http.get("*/api/v1/cart", () => HttpResponse.json(cart([cartLine()]))));

    renderApp("/cart");

    expect(await screen.findByText(/Sign in to preview coupons or points/)).toBeVisible();
    expect(screen.queryByLabelText("Coupon code")).not.toBeInTheDocument();
    expect(screen.queryByLabelText("Points to use")).not.toBeInTheDocument();
  });

  it("shows only the server-returned coupon and points preview", async () => {
    let currentCart = {
      ...cart([cartLine()]),
      availablePoints: 80,
    };
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(currentCart)),
      http.put("*/api/v1/cart/coupon", async ({ request }) => {
        expect(await request.json()).toEqual({ code: "SAVE10" });
        currentCart = {
          ...currentCart,
          couponCode: "SAVE10",
          couponEligible: true,
          totals: { ...currentCart.totals, couponDiscount: inr(50), payable: inr(449) },
        };
        return HttpResponse.json(currentCart);
      }),
      http.put("*/api/v1/cart/points", async ({ request }) => {
        expect(await request.json()).toEqual({ points: 20 });
        currentCart = {
          ...currentCart,
          pointsSelected: 20,
          pointsEligible: true,
          totals: { ...currentCart.totals, pointsValue: inr(20), payable: inr(429) },
        };
        return HttpResponse.json(currentCart);
      }),
      http.delete("*/api/v1/cart/coupon", () => {
        currentCart = {
          ...currentCart,
          couponCode: undefined,
          couponEligible: undefined,
          totals: { ...currentCart.totals, couponDiscount: inr(0), payable: inr(499) },
        };
        return HttpResponse.json(currentCart);
      }),
      http.delete("*/api/v1/cart/points", () => {
        currentCart = {
          ...currentCart,
          pointsSelected: undefined,
          pointsEligible: undefined,
          totals: { ...currentCart.totals, pointsValue: inr(0), payable: inr(499) },
        };
        return HttpResponse.json(currentCart);
      }),
    );

    renderApp("/cart", member);

    fireEvent.change(await screen.findByLabelText("Coupon code"), { target: { value: "SAVE10" } });
    fireEvent.click(screen.getByRole("button", { name: "Preview coupon" }));
    expect(await screen.findByText("Coupon SAVE10 is eligible.")).toBeVisible();
    expect(screen.getByText("₹50.00")).toBeVisible();

    fireEvent.change(screen.getByLabelText("Points to use"), { target: { value: "20" } });
    fireEvent.click(screen.getByRole("button", { name: "Preview points" }));
    expect(await screen.findByText("20 points selected.")).toBeVisible();
    expect(screen.getByText("₹20.00")).toBeVisible();
    expect(screen.getByText(/preview only; benefits are not redeemed/i)).toBeVisible();

    fireEvent.click(screen.getByRole("button", { name: "Remove coupon" }));
    await waitFor(() => expect(screen.queryByText("Coupon SAVE10 is eligible.")).not.toBeInTheDocument());
    fireEvent.click(screen.getByRole("button", { name: "Remove points" }));
    await waitFor(() => expect(screen.queryByText("20 points selected.")).not.toBeInTheDocument());
  });

  it("reports ineligible benefits with no claimed savings", async () => {
    const ineligibleCart = {
      ...cart([cartLine()]),
      couponCode: "NOT-ELIGIBLE",
      couponEligible: false,
      availablePoints: 0,
      pointsSelected: 0,
      pointsEligible: false,
    };
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json(ineligibleCart)),
      http.put("*/api/v1/cart/coupon", () => HttpResponse.json(ineligibleCart)),
      http.put("*/api/v1/cart/points", () => HttpResponse.json(ineligibleCart)),
    );

    renderApp("/cart", member);

    expect(await screen.findByText("Coupon NOT-ELIGIBLE is not eligible.")).toBeVisible();
    expect(screen.getByText("No points are available.")).toBeVisible();
  });

  it("shows coupon preview errors without converting them into success", async () => {
    server.use(
      http.get("*/api/v1/cart", () => HttpResponse.json({ ...cart([cartLine()]), availablePoints: 0 })),
      http.put("*/api/v1/cart/coupon", () =>
        HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 }),
      ),
    );

    renderApp("/cart", member);

    fireEvent.change(await screen.findByLabelText("Coupon code"), { target: { value: "UNKNOWN" } });
    fireEvent.click(screen.getByRole("button", { name: "Preview coupon" }));

    await waitFor(() => expect(screen.getByRole("alert")).toBeVisible());
    expect(screen.queryByText(/is eligible/i)).not.toBeInTheDocument();
  });
});
