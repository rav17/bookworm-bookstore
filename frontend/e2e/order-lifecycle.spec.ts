import { randomUUID } from "node:crypto";
import AxeBuilder from "@axe-core/playwright";
import type { Browser, Page, Route } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import {
  assertRunOwnedOperationsContext,
  expect,
  lifecycleBook,
  test,
} from "./fixtures";

type MemberIdentity = { username: string; password: string };
type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiOrder = components["schemas"]["Order"];
type ApiReturnPage = components["schemas"]["OrderReturnPage"];
type ApiReturn = components["schemas"]["OrderReturn"];
type ReturnState = components["schemas"]["OrderReturn"]["status"];

let foreignOrderId: string;
let cancellationOrderId: string;
let interruptedCancellationOrderId: string;
let shippedOrderId: string;
let deliveredOrderId: string;
let interruptedReturnOrderId: string;
let digitalOrderId: string;
let keyboardCancellationOrderId: string;
let keyboardReturnOrderId: string;

const wcagTags = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

async function reviewLifecycleAxe(page: Page, state: string) {
  const results = await new AxeBuilder({ page }).withTags(wcagTags).analyze();
  const report = {
    state,
    ruleResults: results.violations.map((violation) => ({
      id: violation.id,
      impact: violation.impact,
      targets: violation.nodes.map((node) => node.target),
    })),
    passedRuleCount: results.passes.length,
    incompleteRuleCount: results.incomplete.length,
  };
  await test.info().attach(`axe-lifecycle-${state}.json`, {
    body: JSON.stringify(report, null, 2),
    contentType: "application/json",
  });
  const seriousOrCritical = results.violations.filter(
    (violation) => violation.impact === "serious" || violation.impact === "critical",
  );
  console.log(`[F-011 axe] ${state}: ${seriousOrCritical.length} serious/critical, ${results.violations.length} total`);
  expect(seriousOrCritical, JSON.stringify(report, null, 2)).toEqual([]);
}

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
    const count = await removeButtons.count();
    await removeButtons.first().click();
    await expect(removeButtons).toHaveCount(count - 1);
  }
}

async function addBook(page: Page, format: "EBOOK" | "PAPERBACK") {
  const detailResponse = page.waitForResponse(
    (response) =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname === `/api/v1/books/${lifecycleBook.id}`,
  );
  await page.goto(`/books/${lifecycleBook.id}`);
  const detail = await (await detailResponse).json() as ApiBookDetail;
  const selectedFormat = detail.formats.find((candidate) => candidate.format === format);
  expect(selectedFormat).toBeDefined();
  await page.getByRole("radio", {
    name: format === "EBOOK" ? /ebook/i : /paperback/i,
  }).check();
  await page.getByLabel("Quantity").fill(format === "PAPERBACK" ? "2" : "1");
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
}

async function ensureDefaultAddress(page: Page) {
  await page.goto("/addresses");
  await expect(page.getByRole("heading", { name: "Your delivery addresses" })).toBeVisible();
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
  await page.getByLabel("Address label").fill("Lifecycle E2E");
  await page.getByLabel("Recipient name").fill("Lifecycle Reader");
  await page.getByLabel("Phone number").fill("+919876543210");
  await page.getByLabel("Address line 1").fill("12 Paper Lane");
  await page.getByLabel("City / locality").fill("Pune");
  await page.getByLabel("State / region").fill("Maharashtra");
  await page.getByLabel("Postal code").fill("411001");
  await page.getByLabel("Country code").fill("IN");
  await page.getByRole("button", { name: "Save address" }).click();
  const addressCard = page.getByRole("article", { name: "Lifecycle E2E address" });
  await expect(addressCard).toBeVisible();
  const makeDefault = addressCard.getByRole("button", { name: "Make default" });
  if (await makeDefault.count() > 0) {
    await makeDefault.click();
  }
  await expect(addressCard).toContainText("Default address");
}

async function createOrder(page: Page, format: "EBOOK" | "PAPERBACK"): Promise<string> {
  await clearBasket(page);
  await addBook(page, format);
  await page.goto("/checkout");
  if (format === "EBOOK") {
    await expect(page.getByText("Digital-only basket — no delivery address is needed.")).toBeVisible();
  } else {
    await expect(page.getByText("Digital-only basket — no delivery address is needed.")).toHaveCount(0);
  }
  await page.getByRole("checkbox", { name: "I accept the current checkout terms" }).check();
  await page.getByRole("button", { name: "Place order" }).click();
  await expect(page).toHaveURL(/\/orders\/[0-9a-f-]+\/payment$/i);
  const orderId = new URL(page.url()).pathname.split("/")[2];
  await page.getByRole("tab", { name: "UPI" }).click();
  await page.getByRole("button", { name: "Complete simulated payment" }).click();
  await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
  return orderId;
}

async function readOrder(page: Page, orderId: string): Promise<ApiOrder> {
  const response = await page.request.get(new URL(`/api/v1/orders/${orderId}`, page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiOrder;
}

async function readReturns(page: Page, orderId: string): Promise<ApiReturnPage> {
  const response = await page.request.get(
    new URL(`/api/v1/orders/${orderId}/returns`, page.url()).toString(),
  );
  expect(response.ok()).toBeTruthy();
  return await response.json() as ApiReturnPage;
}

async function operationsPage(browser: Browser, identity: MemberIdentity): Promise<Page> {
  const page = await browser.newPage();
  await signIn(page, identity);
  return page;
}

async function postOperationsAction(page: Page, path: string, body: object): Promise<void> {
  assertRunOwnedOperationsContext();
  const csrfToken = (await page.context().cookies())
    .find((cookie) => cookie.name === "XSRF-TOKEN")?.value;
  if (!csrfToken) {
    throw new Error("The run-owned operations session has no CSRF cookie.");
  }
  const result = await page.evaluate(async ({ requestPath, requestBody, key, token }) => {
    const response = await fetch(requestPath, {
      method: "POST",
      credentials: "same-origin",
      headers: {
        "Content-Type": "application/json",
        "X-XSRF-TOKEN": token,
        "Idempotency-Key": `"${key}"`,
      },
      body: JSON.stringify(requestBody),
    });
    return { status: response.status };
  }, { requestPath: path, requestBody: body, key: randomUUID(), token: csrfToken });
  if (result.status !== 200) {
    throw new Error(`The run-owned operations action failed with HTTP ${result.status}.`);
  }
}

async function advanceShipment(page: Page, orderId: string, status: "SHIPPED" | "DELIVERED") {
  await postOperationsAction(
    page,
    `/api/v1/operations/orders/${orderId}/shipment-events`,
    { status },
  );
}

async function advanceReturn(page: Page, returnId: string) {
  await postOperationsAction(
    page,
    `/api/v1/operations/returns/${returnId}/shipment-events`,
    { status: "IN_TRANSIT" },
  );
  await postOperationsAction(
    page,
    `/api/v1/operations/returns/${returnId}/shipment-events`,
    { status: "RECEIVED" },
  );
  await postOperationsAction(
    page,
    `/api/v1/operations/returns/${returnId}/decision`,
    { decision: "ACCEPTED" },
  );
}

function customerReturnStatus(status: ReturnState): string {
  const labels: Record<ReturnState, string> = {
    REQUESTED: "Return requested",
    IN_TRANSIT: "Return in transit",
    RECEIVED: "Return received",
    ACCEPTED: "Return accepted",
    REJECTED: "Return not accepted",
    REFUND_PENDING: "Refund pending",
    REFUNDED: "Refund completed",
  };
  return labels[status];
}

test.describe("customer order lifecycle", () => {
  test.beforeAll(async ({
    browser,
    shoppingMember,
    secondMemberIdentity,
    operationsMember,
  }) => {
    test.setTimeout(240_000);
    const page = await browser.newPage();
    try {
      await signIn(page, secondMemberIdentity);
      await ensureDefaultAddress(page);
      foreignOrderId = await createOrder(page, "EBOOK");
      await page.context().clearCookies();

      await signIn(page, shoppingMember);
      await ensureDefaultAddress(page);
      cancellationOrderId = await createOrder(page, "EBOOK");
      interruptedCancellationOrderId = await createOrder(page, "EBOOK");
      shippedOrderId = await createOrder(page, "PAPERBACK");
      deliveredOrderId = await createOrder(page, "PAPERBACK");
      interruptedReturnOrderId = await createOrder(page, "PAPERBACK");
      digitalOrderId = await createOrder(page, "EBOOK");
      keyboardCancellationOrderId = await createOrder(page, "EBOOK");
      keyboardReturnOrderId = await createOrder(page, "PAPERBACK");
    } finally {
      await page.close();
    }

    const operator = await operationsPage(browser, operationsMember);
    try {
      await advanceShipment(operator, shippedOrderId, "SHIPPED");
      await advanceShipment(operator, deliveredOrderId, "SHIPPED");
      await advanceShipment(operator, deliveredOrderId, "DELIVERED");
      await advanceShipment(operator, interruptedReturnOrderId, "SHIPPED");
      await advanceShipment(operator, interruptedReturnOrderId, "DELIVERED");
      await advanceShipment(operator, keyboardReturnOrderId, "SHIPPED");
      await advanceShipment(operator, keyboardReturnOrderId, "DELIVERED");
    } finally {
      await operator.close();
    }
  });

  test("presents confirmed, shipped, delivered, and digital-only states without invented tracking", async ({
    page,
    shoppingMember,
  }) => {
    await signIn(page, shoppingMember);

    const digitalOrder = await readOrder(page, digitalOrderId);
    expect(digitalOrder.items.every((item) => item.deliveryClass === "DIGITAL")).toBe(true);
    await page.goto(`/orders/${digitalOrderId}`);
    await expect(page.getByText("Current status:").filter({ hasText: "Confirmed" })).toBeVisible();
    await expect(page.getByText(/Approximate delivery:/)).toHaveCount(0);

    await page.goto(`/orders/${shippedOrderId}`);
    await expect(page.getByText("Current status:").filter({ hasText: "Shipped" })).toBeVisible();
    await expect(page.getByRole("button", { name: /cancel order/i })).toHaveCount(0);
    await expect(page.getByText(/carrier|tracking number|track shipment/i)).toHaveCount(0);

    await page.goto(`/orders/${deliveredOrderId}`);
    await expect(page.getByText("Current status:").filter({ hasText: "Delivered" })).toBeVisible();
    await expect(page.getByRole("heading", { name: "Returns and refund progress" })).toBeVisible();
    await expect(page.getByRole("button", { name: /record shipment|accept return|reject return/i })).toHaveCount(0);
    await expect(page.getByText(/carrier|tracking number|track shipment/i)).toHaveCount(0);
  });

  test("cancels a confirmed order only after explicit confirmation and preserves its snapshots", async ({
    page,
    shoppingMember,
  }) => {
    const requests: string[] = [];
    await signIn(page, shoppingMember);
    const before = await readOrder(page, cancellationOrderId);
    page.on("request", (request) => {
      if (request.method() === "POST" && new URL(request.url()).pathname.endsWith("/cancellation")) {
        requests.push(request.headers()["idempotency-key"] ?? "");
      }
    });

    await page.goto(`/orders/${cancellationOrderId}`);
    await page.getByRole("button", { name: "Cancel order" }).click();
    await expect(page.getByText("Are you sure you want to cancel this order?")).toBeVisible();
    expect(requests).toHaveLength(0);
    await page.getByRole("button", { name: "Confirm cancellation" }).click();

    await expect(page.getByText(/Cancellation accepted on/)).toBeVisible();
    await expect(page.getByText("Refund status: Refund pending")).toBeVisible();
    await expect(page.getByText(/Refund amount:/)).toBeVisible();
    expect(requests).toHaveLength(1);
    expect(requests[0]).toMatch(/^"[0-9a-f-]{36}"$/i);

    const after = await readOrder(page, cancellationOrderId);
    expect(after.status).toBe("CANCELLED");
    expect(after.items).toEqual(before.items);
    expect(after.totals).toEqual(before.totals);
    expect(after.deliveryAddress).toEqual(before.deliveryAddress);
    expect(after.placedAt).toBe(before.placedAt);
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
  });

  test("reconciles an accepted cancellation after a dropped response and reload without a duplicate POST", async ({
    page,
    shoppingMember,
  }) => {
    let postCount = 0;
    let revealAcceptedResult = false;
    const keys: string[] = [];
    const serverStatuses: number[] = [];
    await page.route(`**/api/v1/orders/${interruptedCancellationOrderId}/cancellation`, async (route: Route) => {
      if (route.request().method() === "POST") {
        postCount += 1;
        keys.push(route.request().headers()["idempotency-key"] ?? "");
        const response = await route.fetch();
        serverStatuses.push(response.status());
        await route.abort("failed");
        return;
      }
      // Until reload, the browser must not learn the accepted cancellation from any read.
      if (route.request().method() === "GET" && !revealAcceptedResult) {
        await route.fulfill({
          status: 404,
          contentType: "application/problem+json",
          body: JSON.stringify({
            type: "about:blank",
            title: "Not Found",
            status: 404,
            code: "NOT_FOUND",
            correlationId: "e2e-cancellation-reconciliation",
          }),
        });
        return;
      }
      await route.continue();
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${interruptedCancellationOrderId}`);
    await page.getByRole("button", { name: "Cancel order" }).click();
    await page.getByRole("button", { name: "Confirm cancellation" }).click();
    await expect(page.getByText(/result has not yet been confirmed/i)).toBeVisible();
    expect(postCount).toBe(1);
    expect(serverStatuses).toEqual([200]);
    expect(keys[0]).toMatch(/^"[0-9a-f-]{36}"$/i);
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toContain(
      '"kind":"cancel-order"',
    );
    await expect(page.getByText(/Cancellation accepted/)).toHaveCount(0);

    revealAcceptedResult = true;
    await page.reload();

    await expect(page.getByText(/Cancellation accepted on/)).toBeVisible();
    expect(postCount).toBe(1);
    expect(keys).toEqual([keys[0]]);
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
  });

  test("shows the refreshed shipped state and a non-success error after cancellation rejection", async ({
    page,
    shoppingMember,
  }) => {
    let orderReads = 0;
    await page.route(`**/api/v1/orders/${shippedOrderId}`, async (route) => {
      if (route.request().method() !== "GET") {
        await route.continue();
        return;
      }
      orderReads += 1;
      const response = await route.fetch();
      if (orderReads <= 2) {
        const body = await response.json() as ApiOrder;
        body.status = "CONFIRMED";
        await route.fulfill({ response, json: body });
        return;
      }
      await route.fulfill({ response });
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${shippedOrderId}`);
    await expect(page.getByRole("button", { name: "Cancel order" })).toBeVisible();
    await page.getByRole("button", { name: "Cancel order" }).click();
    await page.getByRole("button", { name: "Confirm cancellation" }).click();

    await expect(page.getByRole("alert")).toContainText(/conflicts with the current state/i);
    await expect(page.getByText("Current status:").filter({ hasText: "Shipped" })).toBeVisible();
    await expect(page.getByText(/Cancellation accepted/)).toHaveCount(0);
    await expect(page.getByRole("button", { name: /cancel order/i })).toHaveCount(0);
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
  });

  test("shows an explicit return rejection when the server confirms the order is not delivered", async ({
    page,
    shoppingMember,
  }) => {
    let orderReads = 0;
    await page.route(`**/api/v1/orders/${shippedOrderId}`, async (route) => {
      if (route.request().method() !== "GET") {
        await route.continue();
        return;
      }
      orderReads += 1;
      const response = await route.fetch();
      if (orderReads === 1) {
        const body = await response.json() as ApiOrder;
        body.status = "DELIVERED";
        await route.fulfill({ response, json: body });
        return;
      }
      await route.fulfill({ response });
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${shippedOrderId}`);
    await page.getByRole("radio", { name: "Damaged" }).check();
    await page.getByRole("spinbutton", { name: new RegExp(lifecycleBook.title) }).fill("1");
    await page.getByRole("button", { name: "Review return request" }).click();
    await page.getByRole("button", { name: "Submit return request" }).click();

    await expect(page.getByRole("alert")).toContainText(/conflicts with the current state/i);
    await expect(page.getByText("Current status:").filter({ hasText: "Shipped" })).toBeVisible();
    await expect(page.getByText(/Return status: Return requested/)).toHaveCount(0);
    await expect(page.getByRole("button", { name: "Review return request" })).toHaveCount(0);
    expect(await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
  });

  test("reconciles an accepted return after a dropped response and reload without a duplicate POST", async ({
    page,
    shoppingMember,
  }) => {
    let acceptedReturnId = "";
    let revealAcceptedResult = false;
    let postCount = 0;
    const sentKeys: string[] = [];
    const serverStatuses: number[] = [];
    await page.route(`**/api/v1/orders/${interruptedReturnOrderId}/returns`, async (route) => {
      if (route.request().method() === "POST") {
        postCount += 1;
        sentKeys.push(route.request().headers()["idempotency-key"] ?? "");
        const response = await route.fetch();
        serverStatuses.push(response.status());
        if (response.ok()) {
          acceptedReturnId = (await response.json() as ApiReturn).id;
        }
        await route.abort("failed");
        return;
      }
      // Until reload, the browser must not learn the accepted return from any read.
      if (route.request().method() === "GET" && acceptedReturnId && !revealAcceptedResult) {
        const response = await route.fetch();
        const data = await response.json() as ApiReturnPage;
        await route.fulfill({
          response,
          json: { ...data, items: data.items.filter((item) => item.id !== acceptedReturnId) },
        });
        return;
      }
      await route.continue();
    });

    await signIn(page, shoppingMember);
    await page.goto(`/orders/${interruptedReturnOrderId}`);
    await page.getByRole("radio", { name: "Incorrect item" }).check();
    await page.getByRole("spinbutton", { name: new RegExp(lifecycleBook.title) }).fill("1");
    await page.getByRole("button", { name: "Review return request" }).click();
    await page.getByRole("button", { name: "Submit return request" }).click();

    await expect(page.getByText(/request has not yet been confirmed/i)).toBeVisible();
    expect(postCount).toBe(1);
    expect(serverStatuses).toHaveLength(1);
    expect(serverStatuses[0]).toBeGreaterThanOrEqual(200);
    expect(serverStatuses[0]).toBeLessThan(300);
    expect(sentKeys[0]).toMatch(/^"[0-9a-f-]{36}"$/i);
    const saved = await page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"));
    expect(saved).toContain('"kind":"request-return"');
    expect(saved).toContain('"reason":"INCORRECT"');
    const recovery = JSON.parse(saved ?? "null") as { operations: Array<{ key: string }> };
    expect(recovery.operations[0].key).toBe(sentKeys[0].slice(1, -1));
    await expect(page.getByText("Return status: Return requested")).toHaveCount(0);

    revealAcceptedResult = true;
    await page.reload();

    await expect(page.getByText("Return status: Return requested")).toBeVisible();
    expect(postCount).toBe(1);
    expect((await readReturns(page, interruptedReturnOrderId)).items).toHaveLength(1);
    await expect.poll(() => page.evaluate(() => localStorage.getItem("bookworm.recovery.v1"))).toBeNull();
  });

  test("submits a partial physical return and displays separate trusted shipment/refund progress", async ({
    browser,
    page,
    shoppingMember,
    operationsMember,
  }) => {
    await signIn(page, shoppingMember);
    const before = await readOrder(page, deliveredOrderId);
    expect(before.items[0].quantity).toBe(2);
    await page.goto(`/orders/${deliveredOrderId}`);
    await page.getByRole("radio", { name: "Damaged" }).check();
    const quantity = page.getByRole("spinbutton", { name: new RegExp(lifecycleBook.title) });
    await quantity.fill("1");
    await page.getByRole("button", { name: "Review return request" }).click();
    await expect(page.getByRole("heading", { name: "Review your return request" })).toBeVisible();
    await page.getByRole("button", { name: "Submit return request" }).click();
    await expect(page.getByText("Return status: Return requested")).toBeVisible();
    await expect(page.getByText("Return shipment: Instructions issued")).toBeVisible();

    const pageOfReturns = await readReturns(page, deliveredOrderId);
    expect(pageOfReturns.items).toHaveLength(1);
    const requestedReturn = pageOfReturns.items[0];
    expect(requestedReturn.lines).toEqual([{
      bookFormatId: before.items[0].bookFormatId,
      requestedQuantity: 1,
    }]);
    expect(requestedReturn.lines[0].requestedQuantity).toBeLessThan(before.items[0].quantity);

    const operator = await operationsPage(browser, operationsMember);
    try {
      await advanceReturn(operator, requestedReturn.id);
    } finally {
      await operator.close();
    }

    await page.getByRole("button", { name: "Refresh order progress" }).click();
    const finalReturns = await readReturns(page, deliveredOrderId);
    expect(finalReturns.items).toHaveLength(1);
    const finalReturn = finalReturns.items[0];
    expect(finalReturn.status).toBe("REFUND_PENDING");
    await expect(page.getByText(`Return status: ${customerReturnStatus(finalReturn.status)}`)).toBeVisible();
    await expect(page.getByText("Return shipment: Return shipment closed")).toBeVisible();
    await expect(page.getByText("Refund status: Refund pending")).toBeVisible();
    await expect(page.getByRole("button", { name: /record shipment|accept return|reject return/i })).toHaveCount(0);
    const after = await readOrder(page, deliveredOrderId);
    expect(after.items).toEqual(before.items);
    expect(after.totals).toEqual(before.totals);
    expect(after.deliveryAddress).toEqual(before.deliveryAddress);
    expect(after.placedAt).toBe(before.placedAt);
  });

  test("keeps guest and non-owner lifecycle reads private", async ({
    browser,
    page,
    shoppingMember,
  }) => {
    const guest = await browser.newPage();
    try {
      await guest.goto(`/orders/${foreignOrderId}`);
      await expect(guest.getByRole("heading", { name: "Sign in to view your order" })).toBeVisible();
      await expect(guest.getByText(lifecycleBook.title, { exact: true })).toHaveCount(0);
    } finally {
      await guest.close();
    }

    const lifecycleReads: string[] = [];
    page.on("request", (request) => {
      const pathname = new URL(request.url()).pathname;
      if (pathname.endsWith("/cancellation") || pathname.endsWith("/returns")) {
        lifecycleReads.push(pathname);
      }
    });
    await signIn(page, shoppingMember);
    await page.goto(`/orders/${foreignOrderId}`);
    await expect(page.getByRole("heading", { name: "Order not found" })).toBeVisible();
    await expect(page.getByText("Order Snapshot Recipient")).toHaveCount(0);
    await expect(page.getByText(lifecycleBook.title, { exact: true })).toHaveCount(0);
    expect(lifecycleReads).toEqual([]);
  });

  test("completes cancellation and return steps by keyboard with no serious or critical axe violations", async ({
    page,
    shoppingMember,
  }) => {
    const lifecyclePosts: string[] = [];
    page.on("request", (request) => {
      const pathname = new URL(request.url()).pathname;
      if (request.method() === "POST" && (pathname.endsWith("/cancellation") || pathname.endsWith("/returns"))) {
        lifecyclePosts.push(pathname);
      }
    });
    await signIn(page, shoppingMember);

    await page.goto(`/orders/${keyboardCancellationOrderId}`);
    const cancelButton = page.getByRole("button", { name: "Cancel order" });
    await expect(cancelButton).toBeEnabled();
    await reviewLifecycleAxe(page, "cancellation-available");
    await cancelButton.focus();
    await page.keyboard.press("Enter");
    const prompt = page.getByText("Are you sure you want to cancel this order?");
    await expect(prompt).toBeFocused();
    await reviewLifecycleAxe(page, "cancellation-confirmation");
    await page.keyboard.press("Tab");
    await expect(page.getByRole("button", { name: "Confirm cancellation" })).toBeFocused();
    await page.keyboard.press("Tab");
    await expect(page.getByRole("button", { name: "Keep this order" })).toBeFocused();
    await page.keyboard.press("Enter");
    await expect(cancelButton).toBeFocused();
    expect(lifecyclePosts).toEqual([]);
    await page.keyboard.press("Enter");
    await expect(prompt).toBeFocused();
    await page.keyboard.press("Tab");
    await page.keyboard.press("Enter");
    await expect(page.getByText(/Cancellation accepted on/)).toBeVisible();
    await expect(page.getByRole("heading", { name: "Cancellation and refund" })).toBeFocused();
    await reviewLifecycleAxe(page, "cancellation-accepted");

    await page.goto(`/orders/${keyboardReturnOrderId}`);
    const reviewButton = page.getByRole("button", { name: "Review return request" });
    const quantity = page.getByRole("spinbutton", { name: new RegExp(lifecycleBook.title) });
    await expect(reviewButton).toBeEnabled();
    await reviewLifecycleAxe(page, "return-form");
    await reviewButton.focus();
    await page.keyboard.press("Enter");
    await expect(page.getByRole("alert").filter({ hasText: "Choose a whole-number quantity" })).toBeVisible();
    await reviewLifecycleAxe(page, "return-validation-error");
    for (const invalid of ["3", "1.5"]) {
      await quantity.focus();
      await page.keyboard.press("ControlOrMeta+A");
      await quantity.pressSequentially(invalid);
      await reviewButton.press("Enter");
      await expect(quantity.and(page.locator(":invalid"))).toHaveCount(1);
      await expect(page.getByRole("heading", { name: "Review your return request" })).toHaveCount(0);
      expect(lifecyclePosts).toHaveLength(1);
    }
    await quantity.focus();
    await page.keyboard.press("ControlOrMeta+A");
    await quantity.pressSequentially("0");
    await reviewButton.focus();
    await page.keyboard.press("Shift+Tab");
    await expect(quantity).toBeFocused();
    await page.keyboard.press("Shift+Tab");
    await expect(page.getByRole("radio", { name: "Damaged" })).toBeFocused();
    await page.keyboard.press("ArrowDown");
    await expect(page.getByRole("radio", { name: "Defective" })).toBeChecked();
    await page.keyboard.press("Tab");
    await expect(quantity).toBeFocused();
    await page.keyboard.press("ArrowUp");
    await expect(quantity).toHaveValue("1");
    await page.keyboard.press("Tab");
    await expect(reviewButton).toBeFocused();
    await page.keyboard.press("Enter");
    await expect(page.getByRole("heading", { name: "Review your return request" })).toBeFocused();
    await expect(page.getByText("Reason: Defective")).toBeVisible();
    await reviewLifecycleAxe(page, "return-review");
    await page.keyboard.press("Tab");
    await expect(page.getByRole("button", { name: "Submit return request" })).toBeFocused();
    await page.keyboard.press("Enter");
    await expect(page.getByText("Return status: Return requested")).toBeVisible();
    await expect(page.getByRole("heading", { name: "Returns and refund progress" })).toBeFocused();
    await reviewLifecycleAxe(page, "return-progress");
    expect(lifecyclePosts).toEqual([
      `/api/v1/orders/${keyboardCancellationOrderId}/cancellation`,
      `/api/v1/orders/${keyboardReturnOrderId}/returns`,
    ]);
  });
});
