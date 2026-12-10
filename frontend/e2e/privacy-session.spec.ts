import { randomUUID } from "node:crypto";
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import type { Page, Route } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { expect, seededBooks, test } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiOrder = components["schemas"]["Order"];
type E2eRunState = { StdoutPath: string; StderrPath: string };
type RecoveryEnvelope = {
  version: 1;
  memberId: string;
  operations: Array<Record<string, string | boolean>>;
};

let privateOrderId: string;
let privateOrderTitle: string;
let privateRecipient: string;
let privateAddressLine: string;
let orderRecoveryAtSend: string | null;

async function signIn(page: Page, identity: { username: string; password: string }) {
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
    const count = await removeButtons.count();
    await removeButtons.first().click();
    await expect(removeButtons).toHaveCount(count - 1);
  }
}

async function addPaperback(page: Page) {
  const detailResponse = page.waitForResponse(
    (response) =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname === `/api/v1/books/${seededBooks.lanternArchive.id}`,
  );
  await page.goto(`/books/${seededBooks.lanternArchive.id}`);
  const detail = await (await detailResponse).json() as ApiBookDetail;
  expect(detail.formats.some((format) => format.format === "PAPERBACK")).toBe(true);
  await page.getByRole("radio", { name: /Paperback/i }).check();
  await page.getByLabel("Quantity").fill("1");
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
}

async function readOrder(page: Page, orderId: string): Promise<ApiOrder> {
  const response = await page.request.get(new URL(`/api/v1/orders/${orderId}`, page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiOrder;
}

async function addPrivateAddress(page: Page) {
  const suffix = randomUUID().replaceAll("-", "").slice(0, 12);
  const label = `FR018-${suffix}`;
  privateRecipient = `PRIVATE-RECIPIENT-${suffix}`;
  privateAddressLine = `PRIVATE-ADDRESS-${suffix}`;

  await page.goto("/addresses");
  await page.getByRole("button", { name: "Add address" }).click();
  await page.getByLabel("Address label").fill(label);
  await page.getByLabel("Recipient name").fill(privateRecipient);
  await page.getByLabel("Phone number").fill("+919876543210");
  await page.getByLabel("Address line 1").fill(privateAddressLine);
  await page.getByLabel("City / locality").fill(`CITY-${suffix}`);
  await page.getByLabel("State / region").fill("Maharashtra");
  await page.getByLabel("Postal code").fill("411001");
  await page.getByLabel("Country code").fill("IN");
  await page.getByRole("button", { name: "Save address" }).click();

  const addressCard = page.getByRole("article", { name: `${label} address` });
  await expect(addressCard).toBeVisible();
  const makeDefault = addressCard.getByRole("button", { name: "Make default" });
  if (await makeDefault.count() > 0) {
    await makeDefault.click();
  }
  await expect(addressCard).toContainText("Default address");
}

test.describe("privacy and session regression", () => {
  test.beforeAll(async ({ browser, shoppingMember }) => {
    test.setTimeout(60_000);
    const page = await browser.newPage();
    try {
      await signIn(page, shoppingMember);
      await addPrivateAddress(page);
      await clearBasket(page);
      await addPaperback(page);
      await page.goto("/checkout");
      await expect(page.getByRole("checkbox", { name: "I accept the current checkout terms" })).toBeVisible();

      await page.route("**/api/v1/orders", async (route: Route) => {
        if (route.request().method() === "POST") {
          orderRecoveryAtSend = await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"));
        }
        await route.continue();
      });
      await page.getByRole("checkbox", { name: "I accept the current checkout terms" }).check();
      await page.getByRole("button", { name: "Place order" }).click();
      await page.waitForURL(/\/orders\/[0-9a-f-]+\/payment$/i);
      privateOrderId = new URL(page.url()).pathname.split("/")[2];
      const order = await readOrder(page, privateOrderId);
      privateOrderTitle = order.items[0].title;
      await page.unroute("**/api/v1/orders");
    } finally {
      await page.close();
    }
  });

  test("keeps credentials and private order/address contents out of URLs, storage, and logs", async ({
    page,
    shoppingMember,
  }) => {
    const consoleMessages: string[] = [];
    const visitedUrls: string[] = [];
    page.on("console", (message) => consoleMessages.push(message.text()));
    await signIn(page, shoppingMember);
    const cookies = await page.context().cookies();
    const sessionCookieValues = cookies.filter((cookie) => cookie.httpOnly).map((cookie) => cookie.value);
    const csrfCookie = await page.evaluate(() => {
      const { document } = globalThis as typeof globalThis & { document: { cookie: string } };
      const entry = document.cookie.split("; ").find((cookie) => cookie.startsWith("XSRF-TOKEN="));
      return entry?.slice("XSRF-TOKEN=".length) ?? "";
    });
    const csrfHeaders: string[] = [];
    page.on("request", (request) => {
      const value = request.headers()["x-xsrf-token"];
      if (value) {
        csrfHeaders.push(value);
      }
    });

    let paymentRecoveryAtSend: string | null = null;
    let mockPaymentToken = "";
    await page.route(`**/api/v1/orders/${privateOrderId}/payments`, async (route) => {
      if (route.request().method() === "POST") {
        paymentRecoveryAtSend = await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"));
        const body = route.request().postDataJSON() as { token?: string };
        mockPaymentToken = body.token ?? "";
      }
      await route.continue();
    });

    await page.goto(`/orders/${privateOrderId}/payment`);
    visitedUrls.push(page.url());
    await expect(page.getByRole("tablist", { name: "Payment method" })).toBeVisible();
    await page.getByRole("button", { name: "Complete simulated payment" }).click();
    await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
    visitedUrls.push(page.url());

    const orderEnvelope = JSON.parse(orderRecoveryAtSend ?? "null") as RecoveryEnvelope | null;
    expect(orderEnvelope).not.toBeNull();
    expect(Object.keys(orderEnvelope ?? {}).sort()).toEqual(["memberId", "operations", "version"]);
    expect(Object.keys(orderEnvelope?.operations[0] ?? {}).sort()).toEqual([
      "addressId",
      "key",
      "kind",
      "reviewToken",
    ]);

    const paymentEnvelope = JSON.parse(paymentRecoveryAtSend ?? "null") as RecoveryEnvelope | null;
    expect(paymentEnvelope).not.toBeNull();
    expect(Object.keys(paymentEnvelope ?? {}).sort()).toEqual(["memberId", "operations", "version"]);
    expect(Object.keys(paymentEnvelope?.operations[0] ?? {}).sort()).toEqual([
      "key",
      "kind",
      "method",
      "mockOutcome",
      "orderId",
    ]);
    expect(mockPaymentToken).toBe("tok_success");

    const storageAfterPayment = await page.evaluate(() => ({
      local: Array.from({ length: localStorage.length }, (_, index) => {
        const key = localStorage.key(index);
        return key === null ? "" : `${key}=${localStorage.getItem(key) ?? ""}`;
      }).join("\n"),
      session: Array.from({ length: sessionStorage.length }, (_, index) => {
        const key = sessionStorage.key(index);
        return key === null ? "" : `${key}=${sessionStorage.getItem(key) ?? ""}`;
      }).join("\n"),
    }));
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();

    const runStatePath = fileURLToPath(new URL("./.state/run.json", import.meta.url));
    const runStateText = (await readFile(runStatePath, "utf8")).replace(/^\uFEFF/, "");
    const runState = JSON.parse(runStateText) as E2eRunState;
    const [stdout, stderr] = await Promise.all([
      readFile(runState.StdoutPath, "utf8"),
      readFile(runState.StderrPath, "utf8"),
    ]);
    const urlAndStorage = `${visitedUrls.join("\n")}\n${storageAfterPayment.local}\n${storageAfterPayment.session}`;
    const allObservedText = `${urlAndStorage}\n${consoleMessages.join("\n")}\n${stdout}\n${stderr}`;
    const prohibitedValues = [
      shoppingMember.username,
      shoppingMember.password,
      privateRecipient,
      privateAddressLine,
      csrfCookie,
      mockPaymentToken,
      ...sessionCookieValues,
      ...csrfHeaders,
    ].filter((value) => value.length > 0);
    const containsProhibitedValue = prohibitedValues.some((value) =>
      allObservedText.includes(value) || allObservedText.includes(encodeURIComponent(value)),
    );
    expect(containsProhibitedValue).toBe(false);
    console.log("[T043 privacy] inspected order/payment URLs, local/session storage, browser console, and isolated backend logs; prohibited values absent");
  });

  test("keeps a member's private order hidden after account change and a late response", async ({
    page,
    shoppingMember,
    secondMemberIdentity,
  }) => {
    await signIn(page, shoppingMember);
    await page.goto(`/orders/${privateOrderId}`);
    await expect(page.getByRole("heading", { name: "Order details" })).toBeVisible();
    const privateOrderTitleHeading = page.getByRole("heading", { name: privateOrderTitle, exact: true });
    await expect(privateOrderTitleHeading.first()).toBeVisible();

    let releaseLateResponse: (() => void) | undefined;
    let notifyLateRequest: (() => void) | undefined;
    const lateResponseGate = new Promise<void>((resolve) => {
      releaseLateResponse = resolve;
    });
    const lateRequestStarted = new Promise<void>((resolve) => {
      notifyLateRequest = resolve;
    });
    let delayNextOrderRead = true;
    await page.route(`**/api/v1/orders/${privateOrderId}`, async (route) => {
      if (route.request().method() !== "GET" || !delayNextOrderRead) {
        await route.continue();
        return;
      }
      delayNextOrderRead = false;
      const response = await route.fetch();
      notifyLateRequest?.();
      await lateResponseGate;
      await route.fulfill({ response });
    });

    await page.reload();
    await lateRequestStarted;
    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page.getByRole("main").getByRole("link", { name: "Sign in" })).toBeVisible();
    await page.getByRole("main").getByRole("link", { name: "Sign in" }).click();
    await page.getByLabel("Username").fill(secondMemberIdentity.username);
    await page.getByLabel("Password").fill(secondMemberIdentity.password);
    await page.getByRole("button", { name: "Sign in" }).click();
    await expect(page.getByRole("banner").getByText(`Signed in as ${secondMemberIdentity.username}`)).toBeVisible();
    await expect(page.getByRole("heading", { name: "Order not found" })).toBeVisible();
    releaseLateResponse?.();
    await expect(privateOrderTitleHeading).toHaveCount(0);
    console.log("[T043 privacy] member B receives the indistinguishable not-found view; member A's late order response is ignored");
  });

  test("clears private views and recovery data when the server expires the session", async ({
    page,
    secondMemberIdentity,
  }) => {
    await signIn(page, secondMemberIdentity);
    const memberResponse = await page.request.get(new URL("/api/v1/members/me", page.url()).toString());
    expect(memberResponse.ok()).toBeTruthy();
    const member = await memberResponse.json() as { id: string };
    await page.evaluate((memberId) => {
      localStorage.setItem("bookworm.recovery.v1", JSON.stringify({
        version: 1,
        memberId,
        operations: [{
          kind: "buy-again",
          key: "10000000-0000-4000-8000-000000000002",
          orderId: "10000000-0000-4000-8000-000000000003",
        }],
      }));
    }, member.id);

    await page.route((url) => url.pathname === "/api/v1/orders", async (route) => {
      if (route.request().method() !== "GET") {
        await route.continue();
        return;
      }
      await route.fulfill({
        status: 401,
        contentType: "application/problem+json",
        body: JSON.stringify({
          type: "about:blank",
          title: "Authentication required",
          status: 401,
          code: "AUTHENTICATION_REQUIRED",
          correlationId: "e2e-session-expired",
        }),
      });
    });

    await page.goto("/orders");
    const sessionNotice = page.getByRole("main").getByRole("status").filter({ hasText: /session expired/i });
    await expect(sessionNotice).toBeVisible();
    await expect(sessionNotice.getByRole("link", { name: "Sign in" })).toBeVisible();
    await expect.poll(() => page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
    await expect(page.getByText(privateOrderTitle, { exact: true })).toHaveCount(0);
  });
});
