import type { Page, Route } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { formatPrice } from "../src/shared/lib/format";
import { expect, seededBooks, test } from "./fixtures";

type MemberIdentity = { username: string; password: string };
type ApiCart = components["schemas"]["Cart"];
type ApiOrder = components["schemas"]["Order"];

let confirmedOrderId: string;
let pendingOrderId: string;
let foreignOrderId: string;

async function signIn(page: Page, identity: MemberIdentity) {
  await page.goto("/sign-in");
  await page.getByLabel("Username").fill(identity.username);
  await page.getByLabel("Password").fill(identity.password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("banner").getByText(`Signed in as ${identity.username}`)).toBeVisible();
}

async function clearBasket(page: Page) {
  await page.goto("/cart");
  const removeButtons = page.getByRole("button", { name: /^Remove / });
  while (await removeButtons.count() > 0) {
    const remaining = await removeButtons.count();
    await removeButtons.first().click();
    await expect(removeButtons).toHaveCount(remaining - 1);
  }
}

async function addDigitalBook(page: Page) {
  await page.goto(`/books/${seededBooks.lanternArchive.id}`);
  await page.getByRole("radio", { name: /ebook/i }).check();
  await page.getByLabel("Quantity").fill("1");
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
}

async function createOrder(page: Page, confirmed: boolean): Promise<string> {
  await clearBasket(page);
  await addDigitalBook(page);
  await page.goto("/checkout");
  await page.getByRole("checkbox", { name: "I accept the current checkout terms" }).check();
  await page.getByRole("button", { name: "Place order" }).click();
  await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
  const id = new URL(page.url()).pathname.split("/")[2];
  if (confirmed) {
    await page.getByRole("tab", { name: "UPI" }).click();
    await page.getByRole("button", { name: "Complete simulated payment" }).click();
    await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
  }
  return id;
}

async function readCart(page: Page): Promise<ApiCart> {
  const response = await page.request.get(new URL("/api/v1/cart", page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiCart;
}

async function readOrder(page: Page, id: string): Promise<ApiOrder> {
  const response = await page.request.get(new URL(`/api/v1/orders/${id}`, page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiOrder;
}

test.describe("order history and Buy Again", () => {
  test.beforeAll(async ({ browser, shoppingMember, secondMemberIdentity }) => {
    const page = await browser.newPage();
    try {
      await signIn(page, secondMemberIdentity);
      foreignOrderId = await createOrder(page, true);
      await page.context().clearCookies();
      await signIn(page, shoppingMember);
      confirmedOrderId = await createOrder(page, true);
      pendingOrderId = await createOrder(page, false);
    } finally {
      await page.close();
    }
  });

  test("shows loading, retries an unavailable service, and renders an empty history", async ({ page, shoppingMember }) => {
    let attempts = 0;
    await page.route("**/api/v1/orders**", async (route) => {
      const request = route.request();
      const pathname = new URL(request.url()).pathname;
      if (request.method() !== "GET" || pathname !== "/api/v1/orders") {
        await route.continue();
        return;
      }
      attempts += 1;
      if (attempts === 1) {
        await route.fulfill({
          status: 503,
          contentType: "application/problem+json",
          body: JSON.stringify({
            type: "about:blank",
            title: "Service Unavailable",
            status: 503,
            code: "SERVICE_UNAVAILABLE",
            correlationId: "e2e-orders-unavailable",
          }),
        });
        return;
      }
      await new Promise((resolve) => setTimeout(resolve, 120));
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ items: [], page: 0, size: 20, totalElements: 0 }),
      });
    });

    await signIn(page, shoppingMember);
    await page.goto("/orders");
    await expect(page.getByRole("alert")).toContainText(/temporarily unavailable/i);
    await page.getByRole("button", { name: "Try again" }).click();
    await expect(page.getByText("Loading your order history…")).toBeVisible();
    await expect(page.getByRole("heading", { name: "No orders yet" })).toBeVisible();
    expect(attempts).toBe(2);
  });

  test("paginates owner history and renders saved snapshots and status history", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    await page.goto("/orders?size=1");
    await expect(page.getByRole("link", { name: /order reference/i }).first()).toBeVisible();
    const orderLinks = page.locator(".order-card a");
    const firstPageOrder = await orderLinks.first().getAttribute("href");
    await page.getByRole("button", { name: "Next page" }).click();
    await expect(orderLinks.first()).not.toHaveAttribute("href", firstPageOrder ?? "");

    await page.goto(`/orders/${confirmedOrderId}`);
    const confirmed = await readOrder(page, confirmedOrderId);
    await expect(page.getByRole("heading", { name: "Order details" })).toBeVisible();
    await expect(page.getByText(confirmed.items[0].title)).toBeVisible();
    await expect(page.getByRole("region", { name: "Order status history" })).toBeVisible();
    await expect(page.getByRole("region", { name: "Order status history" })
      .getByText("Payment pending", { exact: true })).toBeVisible();
    await expect(page.getByRole("status").getByText("Confirmed", { exact: true })).toBeVisible();

    await page.goto(`/orders/${foreignOrderId}`);
    await expect(page.getByRole("heading", { name: "Order not found" })).toBeVisible();
    await expect(page.getByText(confirmed.items[0].title)).toHaveCount(0);
  });

  test("refreshes eligibility before resuming and never charges on navigation", async ({ page, shoppingMember }) => {
    let detailReads = 0;
    let paymentSubmissions = 0;
    await page.route(`**/api/v1/orders/${pendingOrderId}`, async (route) => {
      if (route.request().method() !== "GET") {
        await route.continue();
        return;
      }
      detailReads += 1;
      const response = await route.fetch();
      if (detailReads < 2) {
        await route.fulfill({ response });
        return;
      }
      const body = await response.json() as ApiOrder;
      body.status = "EXPIRED";
      body.statusHistory = [...body.statusHistory, {
        status: "EXPIRED",
        changedAt: new Date().toISOString(),
      }];
      await route.fulfill({ response, json: body });
    });
    await page.route(`**/api/v1/orders/${pendingOrderId}/payments`, async (route) => {
      if (route.request().method() === "POST") {
        paymentSubmissions += 1;
      }
      await route.continue();
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${pendingOrderId}`);
    await page.getByRole("button", { name: "Resume payment" }).click();
    await expect(page.getByRole("status").filter({ hasText: "Current status:" }))
      .toContainText("Payment window expired");
    expect(new URL(page.url()).pathname).toBe(`/orders/${pendingOrderId}`);
    expect(detailReads).toBeGreaterThanOrEqual(2);
    expect(paymentSubmissions).toBe(0);
  });

  test("reuses the eligible order's payment recovery route without submitting automatically", async ({ page, shoppingMember }) => {
    let paymentSubmissions = 0;
    await page.route(`**/api/v1/orders/${pendingOrderId}/payments`, async (route) => {
      if (route.request().method() === "POST") {
        paymentSubmissions += 1;
      }
      await route.continue();
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${pendingOrderId}`);
    await page.getByRole("button", { name: "Resume payment" }).click();
    await expect(page).toHaveURL(`/orders/${pendingOrderId}/payment`);
    await expect(page.getByRole("button", { name: "Complete simulated payment" })).toBeVisible();
    expect(paymentSubmissions).toBe(0);
  });

  test("reconciles an interrupted Buy Again with the same key and creates no order or payment", async ({ page, shoppingMember }) => {
    const requests: Array<{ key: string | undefined; body: string | null; storage: string | null }> = [];
    let first = true;
    let expectedCart: ApiCart | undefined;
    const orderWrites: string[] = [];
    const paymentWrites: string[] = [];
    page.on("request", (request) => {
      if (request.method() === "POST" && new URL(request.url()).pathname === "/api/v1/orders") {
        orderWrites.push(request.url());
      }
      if (request.method() === "POST" && new URL(request.url()).pathname.endsWith("/payments")) {
        paymentWrites.push(request.url());
      }
    });
    await page.route(`**/api/v1/orders/${confirmedOrderId}/buy-again`, async (route: Route) => {
      const request = route.request();
      if (request.method() !== "POST") {
        await route.continue();
        return;
      }
      requests.push({
        key: request.headers()["idempotency-key"],
        body: request.postData(),
        storage: await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1")),
      });
      if (first) {
        first = false;
        const response = await route.fetch();
        expectedCart = await response.json() as ApiCart;
        await route.fulfill({
          status: 503,
          contentType: "application/problem+json",
          body: JSON.stringify({
            type: "about:blank",
            title: "Service Unavailable",
            status: 503,
            code: "SERVICE_UNAVAILABLE",
            correlationId: "e2e-buy-again-interrupted",
          }),
        });
        return;
      }
      await route.continue();
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${confirmedOrderId}`);
    await page.getByRole("button", { name: "Buy Again" }).click();
    await expect(page.getByRole("alert")).toContainText(/temporarily unavailable/i);
    const saved = await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"));
    expect(saved).toContain('"kind":"buy-again"');
    expect(saved).toContain(`"orderId":"${confirmedOrderId}"`);
    expect(saved).not.toContain("unitPrice");

    await page.getByRole("button", { name: "Retry Buy Again" }).click();
    await expect(page.getByRole("heading", { name: "Your basket" })).toBeVisible();
    expect(expectedCart).toBeDefined();
    await expect(
      page.getByRole("region", { name: "Basket summary" })
        .getByText(formatPrice(expectedCart!.items[0].unitPrice), { exact: true }),
    ).toBeVisible();
    expect(requests).toHaveLength(2);
    expect(requests[0].key).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(requests[1]).toEqual(requests[0]);
    expect(requests[0].body).toBeNull();
    expect(requests[0].storage).toContain('"kind":"buy-again"');
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
    expect(orderWrites).toEqual([]);
    expect(paymentWrites).toEqual([]);
    expect((await readCart(page)).itemCount).toBe(expectedCart!.itemCount);
  });

  test("reports unavailable lines without changing the existing basket", async ({ page, shoppingMember }) => {
    await signIn(page, shoppingMember);
    const before = await readCart(page);
    await page.route(`**/api/v1/orders/${confirmedOrderId}/buy-again`, async (route) => {
      if (route.request().method() !== "POST") {
        await route.continue();
        return;
      }
      await route.fulfill({
        status: 409,
        contentType: "application/problem+json",
        body: JSON.stringify({
          type: "about:blank",
          title: "Buy Again Unavailable",
          status: 409,
          code: "BUY_AGAIN_UNAVAILABLE",
          correlationId: "e2e-buy-again-unavailable",
          errors: [{
            field: "bookFormatId/60000000-0000-4000-8000-000000000002",
            reason: "There is not enough shared stock.",
          }],
        }),
      });
    });

    await page.goto(`/orders/${confirmedOrderId}`);
    await page.getByRole("button", { name: "Buy Again" }).click();
    await expect(page.getByRole("alert")).toContainText("There is not enough shared stock.");
    expect(new URL(page.url()).pathname).toBe(`/orders/${confirmedOrderId}`);
    expect(await readCart(page)).toEqual(before);
  });
});
