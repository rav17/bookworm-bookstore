import type { Page, Route } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { formatPrice } from "../src/shared/lib/format";
import { expect, seededBooks, test, zeroPayableBook } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiOrderPage = components["schemas"]["OrderPage"];

async function signIn(page: Page, identity: { username: string; password: string }) {
  await page.goto("/sign-in");
  await page.getByLabel("Username").fill(identity.username);
  await page.getByLabel("Password").fill(identity.password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("banner").getByText(`Signed in as ${identity.username}`)).toBeVisible();
}

async function addBookFormat(page: Page, bookId: string, format: "EBOOK" | "PAPERBACK") {
  const detailResponse = page.waitForResponse(
    (response) =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname === `/api/v1/books/${bookId}`,
  );
  await page.goto(`/books/${bookId}`);
  const detail = await (await detailResponse).json() as ApiBookDetail;
  const selectedFormat = detail.formats.find((candidate) => candidate.format === format);
  expect(selectedFormat).toBeDefined();
  await page.getByRole("radio", { name: new RegExp(format === "EBOOK" ? "ebook" : "Paperback", "i") }).check();
  await page.getByLabel("Quantity").fill("1");
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
  return selectedFormat!;
}

async function addDefaultAddress(page: Page) {
  const addressesResponse = page.waitForResponse(
    (response) =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname === "/api/v1/members/me/addresses",
  );
  await page.goto("/addresses");
  await addressesResponse;
  await expect(page.getByRole("button", { name: "Add address" })).toBeVisible();
  const defaultAddress = page.getByRole("article").filter({ hasText: "Default address" });
  if (await defaultAddress.count() > 0) {
    return;
  }
  const savedAddresses = page.getByRole("article");
  if (await savedAddresses.count() > 0) {
    await savedAddresses.first().getByRole("button", { name: "Make default" }).click();
    await expect(defaultAddress).toHaveCount(1);
    return;
  }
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
  await page.getByRole("article", { name: "Home address" }).getByRole("button", { name: "Make default" }).click();
  await expect(page.getByRole("article").filter({ hasText: "Default address" })).toHaveCount(1);
}

async function acceptAndPlace(page: Page) {
  await page.getByRole("checkbox", { name: "I accept the current checkout terms" }).check();
  await page.getByRole("button", { name: "Place order" }).click();
}

async function payWith(page: Page, method: "UPI" | "Credit card", outcome: "Approved" | "Processing") {
  await page.getByRole("tab", { name: method }).click();
  await page.getByRole("tab", { name: outcome }).click();
  await page.getByRole("button", { name: "Complete simulated payment" }).click();
}

async function loseFirstSuccessfulResponse(
  page: Page,
  urlPattern: string,
  capture: (route: Route) => Promise<void>,
) {
  let first = true;
  await page.route(urlPattern, async (route) => {
    if (route.request().method() !== "POST") {
      await route.continue();
      return;
    }
    await capture(route);
    if (!first) {
      await route.continue();
      return;
    }
    first = false;
    const response = await route.fetch();
    expect(response.ok()).toBeTruthy();
    await route.fulfill({
      status: 503,
      contentType: "application/problem+json",
      body: JSON.stringify({
        type: "about:blank",
        title: "Service Unavailable",
        status: 503,
        code: "SERVICE_UNAVAILABLE",
        correlationId: "e2e-response-interruption",
      }),
    });
  });
}

async function readOrders(page: Page): Promise<ApiOrderPage> {
  const response = await page.request.get(new URL("/api/v1/orders", page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiOrderPage;
}

async function clearBasket(page: Page) {
  await page.goto("/cart");
  await expect(page.getByRole("heading", { name: "Your basket", exact: true })).toBeVisible();
  const removeButtons = page.getByRole("button", { name: /^Remove / });
  while (await removeButtons.count() > 0) {
    const count = await removeButtons.count();
    await removeButtons.first().click();
    await expect(removeButtons).toHaveCount(count - 1);
  }
}

test.describe("checkout placement and simulated payment", () => {
  test("recovers lost placement and payment responses with the original keys", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    const paperback = await addBookFormat(page, seededBooks.lanternArchive.id, "PAPERBACK");
    await addDefaultAddress(page);
    const quoteResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/checkout/quote",
    );
    await page.goto("/checkout");
    const checkoutQuote = await (await quoteResponse).json() as components["schemas"]["CheckoutQuote"];
    await expect(
      page.getByRole("region", { name: "Current server totals" }).locator(".cart-summary__payable dd"),
    ).toHaveText(formatPrice({ amount: checkoutQuote.totals.payable, currency: checkoutQuote.currency }));

    const placementRequests: Array<{ key: string | null; body: string | null }> = [];
    await loseFirstSuccessfulResponse(page, "**/api/v1/orders", async (route) => {
      placementRequests.push({
        key: route.request().headers()["idempotency-key"] ?? null,
        body: route.request().postData(),
      });
    });
    await acceptAndPlace(page);
    await expect(page.getByRole("alert")).toBeVisible();
    await page.reload();
    await page.getByRole("button", { name: "Retry order placement" }).click();
    await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
    expect(placementRequests).toHaveLength(2);
    expect(placementRequests[1]).toEqual(placementRequests[0]);

    const paymentRequests: Array<{ key: string | null; body: string | null }> = [];
    const orderId = new URL(page.url()).pathname.split("/")[2];
    await loseFirstSuccessfulResponse(page, `**/api/v1/orders/${orderId}/payments`, async (route) => {
      paymentRequests.push({
        key: route.request().headers()["idempotency-key"] ?? null,
        body: route.request().postData(),
      });
    });
    await payWith(page, "UPI", "Approved");
    await expect(page.getByRole("alert")).toBeVisible();
    await page.reload();
    await page.getByRole("button", { name: "Retry same payment" }).click();
    await expect(page).toHaveURL(`/orders/${orderId}/confirmation`);

    expect(paymentRequests).toHaveLength(2);
    expect(paymentRequests[1]).toEqual(paymentRequests[0]);
    const repeatedPlacement = placementRequests[0];
    const repeatedPayment = paymentRequests[0];
    expect(repeatedPlacement.key).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(repeatedPayment.key).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(repeatedPayment.body).toContain("tok_success");
    expect(await readOrders(page)).toMatchObject({ totalElements: 1 });
    expect(await readOrders(page)).toMatchObject({
      items: [{ items: [{ bookFormatId: paperback.id, quantity: 1 }], status: "CONFIRMED" }],
    });
  });

  test("requires fresh acceptance after a stale-review rejection", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    await addBookFormat(page, seededBooks.lanternArchive.id, "PAPERBACK");
    await addDefaultAddress(page);

    let firstQuote = true;
    await page.route("**/api/v1/checkout/quote**", async (route) => {
      const response = await route.fetch();
      const body = await response.json() as components["schemas"]["CheckoutQuote"];
      if (firstQuote) {
        firstQuote = false;
        body.reviewToken = "0".repeat(64);
      }
      await route.fulfill({ response, json: body });
    });

    await page.goto("/checkout");
    await acceptAndPlace(page);
    await expect(page.getByText("Checkout terms changed. Review and accept the current terms again.")).toBeVisible();
    const acceptance = page.getByRole("checkbox", { name: "I accept the current checkout terms" });
    await expect(acceptance).not.toBeChecked();
    await expect(page.getByRole("button", { name: "Place order" })).toBeDisabled();
    await acceptance.check();
    await page.getByRole("button", { name: "Place order" }).click();
    await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
  });

  test("shows an empty basket count after a successful UPI checkout", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    await addBookFormat(page, seededBooks.lanternArchive.id, "PAPERBACK");
    await addDefaultAddress(page);
    await page.goto("/checkout");
    await acceptAndPlace(page);
    await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);

    await payWith(page, "UPI", "Approved");

    await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Basket (0)" })).toBeVisible();
  });

  test("session expiry during checkout clears the accepted review before any order or payment", async ({
    page,
    shoppingMember,
  }) => {
    await signIn(page, shoppingMember);
    await clearBasket(page);
    await addBookFormat(page, seededBooks.lanternArchive.id, "PAPERBACK");
    await addDefaultAddress(page);
    await page.goto("/checkout");

    const acceptance = page.getByRole("checkbox", { name: "I accept the current checkout terms" });
    await expect(acceptance).toBeVisible();
    await acceptance.check();

    let orderPostCount = 0;
    let paymentPostCount = 0;
    page.on("request", (request) => {
      if (request.method() !== "POST") {
        return;
      }
      const path = new URL(request.url()).pathname;
      if (path === "/api/v1/orders") {
        orderPostCount += 1;
      } else if (/\/api\/v1\/orders\/[^/]+\/payments$/.test(path)) {
        paymentPostCount += 1;
      }
    });

    await page.context().clearCookies();
    const expiredPlacement = page.waitForResponse(
      (response) =>
        response.request().method() === "POST" &&
        new URL(response.url()).pathname === "/api/v1/orders",
    );
    await page.getByRole("button", { name: "Place order" }).click();
    expect((await expiredPlacement).status()).toBe(401);
    const checkoutSignIn = page.getByRole("region", { name: "Review your checkout" })
      .getByRole("link", { name: "Sign in" });
    await expect(checkoutSignIn).toBeVisible();
    await expect(page.getByRole("region", { name: "Current server totals" })).toHaveCount(0);
    await expect(page.getByRole("heading", { name: "Delivery address" })).toHaveCount(0);
    await expect(page.getByRole("checkbox", { name: "I accept the current checkout terms" })).toHaveCount(0);
    await expect.poll(() => page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
    expect(orderPostCount).toBe(1);
    expect(paymentPostCount).toBe(0);

    await checkoutSignIn.click();
    await page.getByLabel("Username").fill(shoppingMember.username);
    await page.getByLabel("Password").fill(shoppingMember.password);
    const freshQuote = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/checkout/quote",
    );
    await page.getByRole("button", { name: "Sign in" }).click();
    expect((await freshQuote).ok()).toBeTruthy();
    await expect(page.getByRole("heading", { name: "Review your checkout" })).toBeVisible();
    await expect(acceptance).not.toBeChecked();
    await expect(page.getByRole("button", { name: "Place order" })).toBeDisabled();
    expect(orderPostCount).toBe(1);
    expect(paymentPostCount).toBe(0);

    await acceptance.check();
    await expect(page.getByRole("button", { name: "Place order" })).toBeEnabled();
    expect(orderPostCount).toBe(1);
    expect(paymentPostCount).toBe(0);
    await clearBasket(page);
  });

  test("supports digital-only checkout without an address", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    await addBookFormat(page, seededBooks.lanternArchive.id, "EBOOK");
    const quoteResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/checkout/quote",
    );
    await page.goto("/checkout");
    await expect(page.getByText("Digital-only basket — no delivery address is needed.")).toBeVisible();
    const quote = await (await quoteResponse).json() as components["schemas"]["CheckoutQuote"];
    expect(quote.deliveryAddress).toBeUndefined();
    await acceptAndPlace(page);
    await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
    await payWith(page, "Credit card", "Approved");
    await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
  });

  test("completes zero-payable checkout without asking for payment details", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    await addBookFormat(page, zeroPayableBook.id, "EBOOK");
    const quoteResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/checkout/quote",
    );
    await page.goto("/checkout");
    const checkoutQuote = await (await quoteResponse).json() as components["schemas"]["CheckoutQuote"];
    await expect(
      page.getByRole("region", { name: "Current server totals" }).locator(".cart-summary__payable dd"),
    ).toHaveText(formatPrice({ amount: checkoutQuote.totals.payable, currency: checkoutQuote.currency }));
    await acceptAndPlace(page);
    await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
    await expect(page.getByText("No payment is due for this order.")).toBeVisible();
    await expect(page.getByRole("tablist", { name: "Payment method" })).toHaveCount(0);
    await page.getByRole("button", { name: "Complete order without payment" }).click();
    await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
    await expect(page.getByText("No payment was required.")).toBeVisible();
    await expect(page.getByLabel(/card number|cvv|expiry|bank credentials|wallet credentials/i)).toHaveCount(0);
  });

  test("keeps a processing payment unresolved and does not show confirmation", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    await addBookFormat(page, seededBooks.lanternArchive.id, "EBOOK");
    await page.goto("/checkout");
    await acceptAndPlace(page);
    await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
    await payWith(page, "UPI", "Processing");
    await expect(page.getByRole("status")).toContainText("Payment is still processing");
    await expect(page.getByRole("heading", { name: "Order confirmed" })).toHaveCount(0);
  });
});
