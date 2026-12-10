import { randomUUID } from "node:crypto";
import AxeBuilder from "@axe-core/playwright";
import type { Page } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { expect, restrictedBook, seededBooks, test } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type BrowserElement = {
  blur(): void;
  closest(selector: string): BrowserElement | null;
  getBoundingClientRect(): { width: number; height: number };
  matches(selector: string): boolean;
  tagName: string;
};
type BrowserStyle = {
  colorScheme: string;
  display: string;
  getPropertyValue(name: string): string;
  outlineColor: string;
  outlineStyle: string;
  outlineWidth: string;
  visibility: string;
};
type BrowserGlobals = {
  document: {
    activeElement: BrowserElement | null;
    documentElement: BrowserElement & { clientWidth: number; scrollWidth: number };
    querySelectorAll(selector: string): BrowserElement[];
  };
  getComputedStyle(element: BrowserElement): BrowserStyle;
};
type ReviewMetrics = {
  viewportWidth: number;
  documentWidth: number;
  colorScheme: string;
  undersizedTargets: { index: number; tag: string; width: number; height: number }[];
  textContrast: Record<string, number>;
  controlContrast: Record<string, number>;
};

const wcagTags = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

async function reviewAxe(page: Page, state: string) {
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
  await test.info().attach(`axe-${state}.json`, {
    body: JSON.stringify(report, null, 2),
    contentType: "application/json",
  });

  const seriousOrCritical = results.violations.filter(
    (violation) => violation.impact === "serious" || violation.impact === "critical",
  );
  console.log(`[T041 axe] ${state}: ${seriousOrCritical.length} serious/critical, ${results.violations.length} total`);
  expect(seriousOrCritical, JSON.stringify(report, null, 2)).toEqual([]);
}

async function reviewResponsiveState(page: Page, state: string) {
  const metrics = await page.evaluate<ReviewMetrics>(() => {
    const { document, getComputedStyle } = globalThis as typeof globalThis & BrowserGlobals;

    function parseColor(value: string): number[] {
      const hex = value.match(/^#([0-9a-f]{6})$/i)?.[1];
      if (hex) {
        return [0, 2, 4].map((index) => Number.parseInt(hex.slice(index, index + 2), 16));
      }
      const channels = value.match(/[\d.]+/g)?.slice(0, 3).map(Number);
      if (!channels || channels.length !== 3) {
        throw new Error("Unable to measure a computed CSS color.");
      }
      return channels;
    }

    function luminance(color: number[]) {
      const channels = color.map((channel) => {
        const normalized = channel / 255;
        return normalized <= 0.04045 ? normalized / 12.92 : ((normalized + 0.055) / 1.055) ** 2.4;
      });
      return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2];
    }

    function contrast(foreground: string, background: string) {
      const values = [luminance(parseColor(foreground)), luminance(parseColor(background))]
        .sort((a, b) => b - a);
      return Number(((values[0] + 0.05) / (values[1] + 0.05)).toFixed(2));
    }

    const root = getComputedStyle(document.documentElement);
    const token = (name: string) => root.getPropertyValue(name).trim();
    const visible = (element: BrowserElement) => {
      const style = getComputedStyle(element);
      const rect = element.getBoundingClientRect();
      return style.display !== "none" && style.visibility !== "hidden" && rect.width > 0 && rect.height > 0;
    };
    const controls = Array.from(document.querySelectorAll(
      'a[href], button:not(:disabled), input:not([type="hidden"]):not(:disabled), select:not(:disabled), textarea:not(:disabled), [role="tab"]',
    )).filter(visible);
    const targets = controls.map((element, index) => {
      const target = element.matches('input[type="radio"], input[type="checkbox"]')
        ? element.closest("label") ?? element
        : element;
      const rect = target.getBoundingClientRect();
      return {
        index,
        tag: target.tagName.toLowerCase(),
        width: Math.round(rect.width),
        height: Math.round(rect.height),
      };
    });
    const background = token("--color-bg");
    const surface = token("--color-surface");
    const textContrast = {
      bodyText: contrast(token("--color-text"), background),
      mutedText: contrast(token("--color-text-muted"), surface),
      linkText: contrast(token("--color-link"), background),
      errorText: contrast(token("--color-danger"), background),
      successText: contrast(token("--color-success"), background),
    };
    const controlContrast = {
      focusIndicator: contrast(token("--color-focus"), background),
      controlBorder: contrast(token("--color-border"), background),
    };

    return {
      viewportWidth: document.documentElement.clientWidth,
      documentWidth: document.documentElement.scrollWidth,
      colorScheme: root.colorScheme,
      undersizedTargets: targets.filter((target) => target.width < 24 || target.height < 24),
      textContrast,
      controlContrast,
    };
  });

  console.log(`[T042 responsive] ${state}: ${JSON.stringify(metrics)}`);
  expect(metrics.colorScheme).toContain("dark");
  expect(metrics.documentWidth).toBeLessThanOrEqual(metrics.viewportWidth);
  expect(metrics.undersizedTargets).toEqual([]);
  expect(Math.min(...Object.values(metrics.textContrast))).toBeGreaterThanOrEqual(4.5);
  expect(Math.min(...Object.values(metrics.controlContrast))).toBeGreaterThanOrEqual(3);
}

async function reviewState(page: Page, state: string) {
  await reviewAxe(page, state);
  await reviewResponsiveState(page, state);
}

async function reviewSkipLink(page: Page, state: string) {
  await page.evaluate(() => {
    const { document } = globalThis as typeof globalThis & BrowserGlobals;
    document.activeElement?.blur();
  });
  await page.keyboard.press("Tab");
  const skipLink = page.locator(".skip-link");
  await expect(skipLink).toBeFocused();
  await expect(skipLink).toBeVisible();
  await expect(skipLink).toHaveCSS("outline-width", "3px");
  const [skipLinkBounds, headerBounds] = await Promise.all([
    skipLink.boundingBox(),
    page.locator(".app-header").boundingBox(),
  ]);
  if (!skipLinkBounds || !headerBounds) {
    throw new Error("Unable to measure the focused skip link and page header.");
  }
  expect(skipLinkBounds.y + skipLinkBounds.height).toBeLessThanOrEqual(headerBounds.y);
  console.log(`[T042 keyboard/focus] ${state}: skip link focused and visible`);
}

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
  const paperback = detail.formats.find((format) => format.format === "PAPERBACK");
  expect(paperback).toBeDefined();
  await page.getByRole("radio", { name: /Paperback/i }).check();
  await page.getByLabel("Quantity").fill("1");
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
}

async function ensureCheckoutAddress(page: Page) {
  await page.goto("/addresses");
  const addressCards = page.getByRole("article");
  if (await addressCards.count() > 0) {
    return;
  }

  await page.getByRole("button", { name: "Add address" }).click();
  await page.getByLabel("Address label").fill("Accessibility Home");
  await page.getByLabel("Recipient name").fill("Accessibility Reader");
  await page.getByLabel("Phone number").fill("+919876543210");
  await page.getByLabel("Address line 1").fill("12 Accessibility Lane");
  await page.getByLabel("City / locality").fill("Pune");
  await page.getByLabel("State / region").fill("Maharashtra");
  await page.getByLabel("Postal code").fill("411001");
  await page.getByLabel("Country code").fill("IN");
  await page.getByRole("button", { name: "Save address" }).click();
  const savedAddress = page.getByRole("article", { name: "Accessibility Home address" });
  await expect(savedAddress).toBeVisible();
}

test.describe("cross-story accessibility review", () => {
  test("public, guest, authentication, and not-found pages pass axe and 320px review", async ({ page }) => {
    test.setTimeout(90_000);
    await page.setViewportSize({ width: 320, height: 900 });
    const publicRoutes = [
      { state: "home", path: "/", heading: "Find your next book" },
      { state: "catalog", path: "/books" },
      { state: "book-detail", path: `/books/${seededBooks.lanternArchive.id}`, heading: seededBooks.lanternArchive.title },
      { state: "restricted-book", path: `/books/${restrictedBook.id}`, heading: "Book not found" },
      { state: "not-found-route", path: "/no-such-page", heading: "Page not found" },
      { state: "register", path: "/register", heading: "Create your account" },
      { state: "sign-in", path: "/sign-in", heading: "Sign in" },
      { state: "guest-basket", path: "/cart" },
      { state: "guest-addresses", path: "/addresses" },
      { state: "guest-checkout", path: "/checkout" },
      { state: "guest-order-history", path: "/orders" },
      { state: "guest-order-detail", path: "/orders/10000000-0000-4000-8000-000000000001" },
      { state: "guest-payment", path: "/orders/10000000-0000-4000-8000-000000000001/payment" },
      { state: "guest-confirmation", path: "/orders/10000000-0000-4000-8000-000000000001/confirmation" },
    ];

    for (const route of publicRoutes) {
      await page.goto(route.path);
      await expect(page.getByRole("main").getByRole("heading").first()).toBeVisible();
      if (route.heading) {
        await expect(page.getByRole("main").getByRole("heading", { name: route.heading })).toBeVisible();
      }
      await reviewSkipLink(page, route.state);
      await reviewState(page, route.state);
      if (route.state === "sign-in") {
        const unknownUser = `missing-${randomUUID().slice(0, 8)}`;
        await page.route("**/api/v1/auth/session", async (route) => {
          await route.fulfill({
            status: 401,
            contentType: "application/problem+json",
            body: JSON.stringify({
              type: "about:blank",
              title: "Invalid credentials",
              status: 401,
              code: "INVALID_CREDENTIALS",
              detail: "Username or password is incorrect.",
              correlationId: "e2e-accessibility-invalid-credentials",
            }),
          });
        });
        await page.getByLabel("Username").fill(unknownUser);
        await page.getByLabel("Password").fill("Review-Invalid-Password-12345");
        const signInResponse = page.waitForResponse(
          (response) =>
            response.request().method() === "POST" &&
            new URL(response.url()).pathname === "/api/v1/auth/session",
        );
        await page.getByRole("button", { name: "Sign in" }).click();
        expect((await signInResponse).status()).toBe(401);
        await expect(page.getByRole("alert")).toContainText("Username or password is incorrect.");
        await reviewState(page, "sign-in-error");
        await page.unroute("**/api/v1/auth/session");
      }
    }
  });

  test("member basket, addresses, checkout, payment, and order states pass axe and responsive review", async ({
    browser,
    page,
    secondMemberIdentity,
  }) => {
    test.setTimeout(90_000);
    await page.setViewportSize({ width: 320, height: 900 });

    const addressOwnerContext = await browser.newContext();
    const addressOwnerPage = await addressOwnerContext.newPage();
    try {
      await addressOwnerPage.setViewportSize({ width: 320, height: 900 });
      await signIn(addressOwnerPage, secondMemberIdentity);
      await addressOwnerPage.goto("/addresses");
      await expect(addressOwnerPage.getByRole("main").getByRole("heading", { name: "Your delivery addresses" })).toBeVisible();
      await reviewState(addressOwnerPage, "member-addresses-empty");

      await addressOwnerPage.getByRole("button", { name: "Add address" }).click();
      await expect(addressOwnerPage.getByRole("heading", { name: "Add a delivery address" })).toBeVisible();
      const autocomplete = [
        ["Address label", "off"],
        ["Recipient name", "name"],
        ["Phone number", "tel"],
        ["Address line 1", "address-line1"],
        ["Address line 2", "address-line2"],
        ["City / locality", "address-level2"],
        ["State / region", "address-level1"],
        ["Postal code", "postal-code"],
        ["Country code", "country"],
      ] as const;
      for (const [label, value] of autocomplete) {
        await expect(addressOwnerPage.getByLabel(label)).toHaveAttribute("autocomplete", value);
      }
      console.log(`[T042 address autocomplete] ${autocomplete.length} fields match their semantic autocomplete values`);
      await reviewState(addressOwnerPage, "member-address-create-form");
    } finally {
      await addressOwnerContext.close();
    }

    await signIn(page, secondMemberIdentity);
    await clearBasket(page);
    await addPaperback(page);
    await page.goto("/cart");
    await expect(page.getByRole("heading", { name: "Your basket" })).toBeVisible();
    await reviewSkipLink(page, "member-basket");
    await reviewState(page, "member-basket");

    await page.getByLabel("Coupon code").fill(`NO-SUCH-${randomUUID().slice(0, 8)}`);
    await page.getByRole("button", { name: "Preview coupon" }).click();
    await expect(page.getByRole("alert")).toBeVisible();
    await reviewState(page, "member-basket-coupon-error");

    await ensureCheckoutAddress(page);
    await page.setViewportSize({ width: 320, height: 900 });
    await page.goto("/checkout");
    await expect(page.getByLabel("Delivery address")).toBeVisible();
    await page.getByLabel("Delivery address").selectOption({ index: 1 });
    await expect(page.getByRole("region", { name: "Current server totals" })).toBeVisible();
    await expect(page.getByRole("checkbox", { name: "I accept the current checkout terms" })).toBeVisible();
    await reviewSkipLink(page, "physical-checkout-review");
    await reviewState(page, "physical-checkout-review");
    await page.getByRole("checkbox", { name: "I accept the current checkout terms" }).check();
    await reviewState(page, "physical-checkout-accepted");

    const placementResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "POST" &&
        new URL(response.url()).pathname === "/api/v1/orders",
    );
    await page.getByRole("button", { name: "Place order" }).click();
    expect((await placementResponse).ok()).toBeTruthy();
    await page.waitForURL(/\/orders\/[0-9a-f-]+\/payment$/i);
    await reviewState(page, "pending-payment");

    const methodTabs = page.getByRole("tablist", { name: "Payment method" });
    for (const name of ["Credit card", "Debit card", "UPI", "External wallet"]) {
      await methodTabs.getByRole("tab", { name }).click();
      await reviewAxe(page, `payment-method-${name.toLowerCase().replaceAll(" ", "-")}`);
    }
    const outcomeTabs = page.getByRole("tablist", { name: "Mock outcome" });
    for (const name of ["Approved", "Declined", "Processing", "Unknown"]) {
      await outcomeTabs.getByRole("tab", { name }).click();
      await reviewAxe(page, `payment-outcome-${name.toLowerCase()}`);
    }

    await methodTabs.getByRole("tab", { name: "UPI" }).focus();
    await page.keyboard.press("ArrowRight");
    await expect(methodTabs.getByRole("tab", { name: "External wallet" })).toBeFocused();
    await page.keyboard.press("Home");
    await expect(methodTabs.getByRole("tab", { name: "Credit card" })).toBeFocused();
    await page.keyboard.press("End");
    await expect(methodTabs.getByRole("tab", { name: "External wallet" })).toBeFocused();
    await page.keyboard.press("ArrowLeft");
    await expect(methodTabs.getByRole("tab", { name: "UPI" })).toBeFocused();

    await outcomeTabs.getByRole("tab", { name: "Approved" }).focus();
    await page.keyboard.press("ArrowRight");
    await expect(outcomeTabs.getByRole("tab", { name: "Declined" })).toBeFocused();
    await page.keyboard.press("End");
    await expect(outcomeTabs.getByRole("tab", { name: "Unknown" })).toBeFocused();
    await page.keyboard.press("ArrowLeft");
    await expect(outcomeTabs.getByRole("tab", { name: "Processing" })).toBeFocused();
    await page.keyboard.press("Home");
    await expect(outcomeTabs.getByRole("tab", { name: "Approved" })).toBeFocused();
    const focusStyle = await page.evaluate(() => {
      const { document, getComputedStyle } = globalThis as typeof globalThis & BrowserGlobals;
      const active = document.activeElement;
      if (!active) {
        throw new Error("No focused payment tab was found.");
      }
      const style = getComputedStyle(active);
      return { outlineStyle: style.outlineStyle, outlineWidth: style.outlineWidth, outlineColor: style.outlineColor };
    });
    expect(focusStyle).toEqual({
      outlineStyle: "solid",
      outlineWidth: "3px",
      outlineColor: "rgb(251, 191, 36)",
    });
    console.log(`[T042 keyboard/focus] payment tabs support Arrow, Home, End with visible focus: ${JSON.stringify(focusStyle)}`);

    await methodTabs.getByRole("tab", { name: "UPI" }).click();
    await outcomeTabs.getByRole("tab", { name: "Approved" }).click();
    await page.getByRole("button", { name: "Complete simulated payment" }).click();
    await expect(page.getByRole("heading", { name: "Order confirmed" })).toBeVisible();
    await expect(page.locator("#main")).toBeFocused();
    await reviewState(page, "order-confirmation");

    const orderId = new URL(page.url()).pathname.split("/")[2];
    let releaseOrderList: (() => void) | undefined;
    let orderListRequested: (() => void) | undefined;
    const orderListGate = new Promise<void>((resolve) => {
      releaseOrderList = resolve;
    });
    const orderListStarted = new Promise<void>((resolve) => {
      orderListRequested = resolve;
    });
    const matchesOrdersPath = (url: URL) => url.pathname === "/api/v1/orders";
    await page.route(matchesOrdersPath, async (route) => {
      const response = await route.fetch();
      orderListRequested?.();
      await orderListGate;
      await route.fulfill({ response });
    });
    await page.goto("/orders");
    await orderListStarted;
    await expect(page.getByText("Loading your order history…")).toBeVisible();
    await reviewState(page, "order-history-loading");
    releaseOrderList?.();
    await expect(page.getByRole("link", { name: /order reference/i }).first()).toBeVisible();
    await page.unroute(matchesOrdersPath);
    await reviewState(page, "order-history");

    await page.route(matchesOrdersPath, async (route) => {
      if (route.request().method() === "GET") {
        await route.fulfill({
          status: 503,
          contentType: "application/problem+json",
          body: JSON.stringify({
            type: "about:blank",
            title: "Service Unavailable",
            status: 503,
            code: "SERVICE_UNAVAILABLE",
            correlationId: "e2e-accessibility-orders-unavailable",
          }),
        });
        return;
      }
      await route.continue();
    });
    await page.goto("/orders");
    await expect(page.getByRole("alert")).toContainText(/temporarily unavailable/i);
    await reviewState(page, "order-history-unavailable");
    await page.unroute(matchesOrdersPath);
    await page.getByRole("button", { name: "Try again" }).click();
    await expect(page.getByRole("link", { name: /order reference/i }).first()).toBeVisible();

    await page.goto(`/orders/${orderId}`);
    await expect(page.getByRole("heading", { name: "Order details" })).toBeVisible();
    await reviewState(page, "order-detail");
  });
});
