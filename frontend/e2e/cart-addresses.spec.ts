import { randomUUID } from "node:crypto";
import type { Page } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { expect, seededBooks, test } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiCart = components["schemas"]["Cart"];
type ApiCheckoutQuote = components["schemas"]["CheckoutQuote"];

function formatInr(amount: number) {
  return new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" }).format(amount);
}

async function readCart(page: Page): Promise<ApiCart> {
  const response = await page.request.get(new URL("/api/v1/cart", page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiCart;
}

async function expectServerTotals(page: Page, totals: ApiCart["totals"]) {
  const summary = page.getByRole("region", { name: "Basket summary" });
  for (const [label, price] of Object.entries(totals)) {
    await expect(summary).toContainText(label === "couponDiscount" ? "Coupon savings" : label === "pointsValue" ? "Points savings" : label[0].toUpperCase() + label.slice(1));
    await expect(summary).toContainText(formatInr(price.amount));
  }
}

async function signIn(page: Page, username: string, password: string) {
  await page.goto("/sign-in");
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("banner").getByText(`Signed in as ${username}`)).toBeVisible();
}

async function addFormat(page: Page, formatCode: "EBOOK" | "PAPERBACK", quantity: number) {
  const detailResponse = page.waitForResponse(
    (response) =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname === `/api/v1/books/${seededBooks.lanternArchive.id}`,
  );
  await page.goto(`/books/${seededBooks.lanternArchive.id}`);
  const detail = await (await detailResponse).json() as ApiBookDetail;
  const format = detail.formats.find((candidate) => candidate.format === formatCode);
  expect(format).toBeDefined();

  await page.getByRole("radio", { name: new RegExp(formatCode === "EBOOK" ? "ebook" : "Paperback", "i") }).check();
  await page.getByLabel("Quantity").fill(String(quantity));
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
  return format!;
}

test.describe("basket, benefits, addresses and quote review", () => {
  test("guest and member can correct their basket, manage addresses and review physical/digital terms", async ({
    page,
    shoppingMember,
  }) => {
    const paperback = await addFormat(page, "PAPERBACK", 2);
    await page.goto("/cart");

    const paperbackLine = page.getByRole("article", { name: "PAPERBACK basket line" });
    await expect(paperbackLine).toBeVisible();
    const initialCart = await readCart(page);
    expect(initialCart.itemCount).toBe(2);
    await expect(page.getByText(`Basket item count: ${initialCart.itemCount}`)).toBeVisible();
    await expectServerTotals(page, initialCart.totals);
    await expect(page.getByText(/Sign in to preview coupons or points/)).toBeVisible();
    await expect(page.getByLabel("Coupon code")).toHaveCount(0);

    await paperbackLine.getByLabel("Quantity for PAPERBACK").fill("9999");
    const unavailableResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "PUT" &&
        new URL(response.url()).pathname === `/api/v1/cart/items/${paperback.id}`,
    );
    await paperbackLine.getByRole("button", { name: "Update PAPERBACK quantity" }).click();
    expect((await unavailableResponse).status()).toBe(409);
    await expect(paperbackLine.getByRole("alert")).toBeVisible();
    await expect(page.getByText("Basket item count: 2")).toBeVisible();

    await paperbackLine.getByLabel("Quantity for PAPERBACK").fill("1");
    const correctionResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "PUT" &&
        new URL(response.url()).pathname === `/api/v1/cart/items/${paperback.id}`,
    );
    await paperbackLine.getByRole("button", { name: "Update PAPERBACK quantity" }).click();
    expect((await correctionResponse).status()).toBe(200);
    const correctedCart = await readCart(page);
    expect(correctedCart.itemCount).toBe(1);
    await expect(page.getByText(`Basket item count: ${correctedCart.itemCount}`)).toBeVisible();
    await expectServerTotals(page, correctedCart.totals);

    await signIn(page, shoppingMember.username, shoppingMember.password);
    await page.goto("/cart");
    await expect(page.getByLabel("Coupon code")).toBeVisible();
    await page.getByLabel("Coupon code").fill(`NO-SUCH-${randomUUID().slice(0, 8)}`);
    await page.getByRole("button", { name: "Preview coupon" }).click();
    await expect(page.getByRole("alert")).toBeVisible();
    await expect(page.getByText(/is eligible/i)).toHaveCount(0);

    await page.goto("/addresses");
    await page.getByRole("button", { name: "Add address" }).click();
    await page.getByLabel("Address label").fill("Home");
    await page.getByLabel("Recipient name").fill("E2E Reader");
    await page.getByLabel("Phone number").fill("+919876543210");
    await page.getByLabel("Address line 1").fill("12 Paper Lane");
    await page.getByLabel("City / locality").fill("Pune");
    await page.getByLabel("State / region").fill("Maharashtra");
    await page.getByLabel("Postal code").fill("411001");
    await page.getByLabel("Country code").fill("IN");
    await page.getByRole("button", { name: "Save address" }).click();
    const savedAddress = page.getByRole("article", { name: "Home address" });

    await savedAddress.getByRole("button", { name: "Edit Home" }).click();
    await page.getByLabel("Address line 1").fill("14 Paper Lane");
    await page.getByRole("button", { name: "Save changes" }).click();
    await expect(savedAddress).toContainText("14 Paper Lane");

    await page.getByRole("button", { name: "Add address" }).click();
    await page.getByLabel("Address label").fill("Office");
    await page.getByLabel("Recipient name").fill("E2E Reader");
    await page.getByLabel("Phone number").fill("+919876543210");
    await page.getByLabel("Address line 1").fill("21 Book Street");
    await page.getByLabel("City / locality").fill("Pune");
    await page.getByLabel("State / region").fill("Maharashtra");
    await page.getByLabel("Postal code").fill("411001");
    await page.getByLabel("Country code").fill("IN");
    await page.getByRole("button", { name: "Save address" }).click();
    const officeAddress = page.getByRole("article", { name: "Office address" });
    await officeAddress.getByRole("button", { name: "Make default" }).click();
    await expect(officeAddress).toContainText("Default address");

    const quoteResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/checkout/quote",
    );
    await page.goto("/checkout");
    const physicalQuoteResponse = await quoteResponse;
    expect(physicalQuoteResponse.status()).toBe(200);
    expect(new URL(physicalQuoteResponse.url()).searchParams.get("addressId")).toBeTruthy();
    const physicalQuote = await physicalQuoteResponse.json() as ApiCheckoutQuote;
    const physicalSummary = page.getByRole("region", { name: "Current server totals" });
    await expect(physicalSummary).toContainText(formatInr(physicalQuote.totals.payable));
    if (physicalQuote.deliveryEstimate?.approximate) {
      await expect(page.getByText(/Estimated delivery \(approximate, not guaranteed\)/)).toBeVisible();
    } else {
      await expect(page.getByText(/Estimated delivery/)).toHaveCount(0);
    }

    await page.goto("/addresses");
    await page.getByRole("button", { name: "Delete Office" }).click();
    await page.getByRole("button", { name: "Delete Home" }).click();
    await expect(page.getByText("You have no saved delivery addresses.")).toBeVisible();

    await page.goto("/cart");
    await page.getByRole("button", { name: "Remove PAPERBACK" }).click();
    await addFormat(page, "EBOOK", 1);
    const digitalQuote = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/checkout/quote",
    );
    await page.goto("/checkout");
    const digitalQuoteResponse = await digitalQuote;
    expect(digitalQuoteResponse.status()).toBe(200);
    await expect(page.getByText("Digital-only basket — no delivery address is needed.")).toBeVisible();
    expect(new URL(digitalQuoteResponse.url()).searchParams.has("addressId")).toBe(false);
    await page.goto("/cart");
    const ebookRemoval = page.getByRole("button", { name: "Remove EBOOK" });
    await ebookRemoval.click();
    await expect(ebookRemoval).toHaveCount(0);
  });
});
