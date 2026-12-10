import AxeBuilder from "@axe-core/playwright";
import type { Page } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { expect, restrictedBook, seededBooks, seededPublisher, test } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiCart = components["schemas"]["Cart"];
type ResponsiveMeasurements = {
  viewportWidth: number;
  documentWidth: number;
  undersizedTargets: { label: string; width: number; height: number }[];
  targetCount: number;
  smallestTarget: { width: number; height: number };
  contrastRatios: Record<string, number>;
};

const wcagTags = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

async function expectNoAxeViolations(page: Page) {
  const results = await new AxeBuilder({ page }).withTags(wcagTags).analyze();
  expect(results.violations, JSON.stringify(results.violations, null, 2)).toEqual([]);
}

function bookResponse(page: Page, bookId: string) {
  return page.waitForResponse(
    (response) => response.request().method() === "GET" && new URL(response.url()).pathname === `/api/v1/books/${bookId}`,
  );
}

test.describe("public catalogue discovery", () => {
  test("reflows at 320 CSS px and preserves keyboard focus and readable controls", async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const routes = [
      { path: "/", ready: page.getByRole("heading", { level: 1, name: "Find your next book" }) },
      { path: "/books?format=PAPERBACK", ready: page.getByRole("status").filter({ hasText: /books? found/ }) },
      { path: `/books/${seededBooks.lanternArchive.id}`, ready: page.getByRole("heading", { level: 1, name: seededBooks.lanternArchive.title }) },
      { path: `/books/${restrictedBook.id}`, ready: page.getByRole("heading", { level: 1, name: "Book not found" }) },
    ];

    for (const route of routes) {
      await page.goto(route.path);
      await expect(route.ready).toBeVisible();
      if (route.path === "/") {
        await expect(page.getByRole("region", { name: "Recommended for You" })).toBeVisible();
        await expect(page.getByRole("region", { name: "Bestsellers this Month" })).toBeVisible();
      }
      if (route.path === `/books/${seededBooks.lanternArchive.id}`) {
        await expect(page.getByRole("region", { name: "Related books" }).getByRole("link").first()).toBeVisible();
      }
      const measurements = await page.evaluate<ResponsiveMeasurements>(`(() => {
        const parseColor = (value) => {
          const hex = value.match(/^#([0-9a-f]{6})$/i)?.[1];
          if (hex) {
            return [0, 2, 4].map((index) => Number.parseInt(hex.slice(index, index + 2), 16));
          }
          const channels = value.slice(value.indexOf("(") + 1, value.indexOf(")"));
          return channels.split(",").slice(0, 3).map((channel) => Number(channel.trim()));
        };
        const luminance = (color) => {
          const channels = color.map((channel) => {
            const normalized = channel / 255;
            return normalized <= 0.04045 ? normalized / 12.92 : ((normalized + 0.055) / 1.055) ** 2.4;
          });
          return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2];
        };
        const contrast = (foreground, background) => {
          const values = [luminance(parseColor(foreground)), luminance(parseColor(background))].sort((a, b) => b - a);
          return Number(((values[0] + 0.05) / (values[1] + 0.05)).toFixed(2));
        };
        const styles = getComputedStyle(document.documentElement);
        const token = (name) => styles.getPropertyValue(name).trim();
        const visible = (element) => {
          const style = getComputedStyle(element);
          const rect = element.getBoundingClientRect();
          return style.display !== "none" && style.visibility !== "hidden" && rect.width > 0 && rect.height > 0;
        };
        const targets = Array.from(document.querySelectorAll(
          'a[href], button:not(:disabled), input:not([type="hidden"]):not(:disabled), select:not(:disabled), textarea:not(:disabled)',
        ))
          .filter(visible)
          .map((element) => {
            const target = element.matches('input[type="radio"], input[type="checkbox"]')
              ? element.closest("label") ?? element
              : element;
            const rect = target.getBoundingClientRect();
            const label = target.getAttribute("aria-label") || target.textContent?.trim() || element.tagName;
            return { label: label.slice(0, 60), width: Math.round(rect.width), height: Math.round(rect.height) };
          });
        const contrastRatios = {
          bodyText: contrast(token("--color-text"), token("--color-bg")),
          mutedText: contrast(token("--color-text-muted"), token("--color-surface")),
          linkText: contrast(token("--color-link"), token("--color-bg")),
          successText: contrast(token("--color-success"), token("--color-bg")),
          warningText: contrast(token("--color-danger"), token("--color-bg")),
          buttonText: contrast(token("--color-on-accent"), token("--color-accent")),
        };
        return {
          viewportWidth: document.documentElement.clientWidth,
          documentWidth: document.documentElement.scrollWidth,
          undersizedTargets: targets.filter((target) => target.width < 24 || target.height < 24),
          targetCount: targets.length,
          smallestTarget: {
            width: Math.min(...targets.map((target) => target.width)),
            height: Math.min(...targets.map((target) => target.height)),
          },
          contrastRatios,
        };
      })()`);

      console.log(`[US1 responsive review] ${route.path}: ${JSON.stringify(measurements)}`);
      expect(measurements.documentWidth).toBeLessThanOrEqual(measurements.viewportWidth);
      expect(measurements.undersizedTargets).toEqual([]);
      expect(Math.min(...Object.values(measurements.contrastRatios))).toBeGreaterThanOrEqual(4.5);

      await page.keyboard.press("Tab");
      const skipLink = page.locator(".skip-link");
      await expect(skipLink).toBeFocused();
      await expect(skipLink).toBeVisible();
      await expect(skipLink).toHaveCSS("outline-width", "3px");
      await expect(skipLink).toHaveCSS("position", "static");
    }
  });

  test("home shows curated sections and is accessible", async ({ page }) => {
    await page.goto("/");

    await expect(page.getByRole("heading", { level: 1, name: "Find your next book" })).toBeVisible();
    const recommended = page.getByRole("region", { name: "Recommended for You" });
    await expect(recommended).toContainText("not based on your order history");
    await expect(recommended.getByRole("link", { name: seededBooks.lanternArchive.title })).toBeVisible();
    await expect(page.getByRole("region", { name: "Bestsellers this Month" })).toBeVisible();
    await expectNoAxeViolations(page);
  });

  test("filters are kept in the URL and restored after viewing a book", async ({ page }) => {
    await page.goto("/books");
    await expect(page.getByRole("status").filter({ hasText: /books? found/ })).toBeVisible();

    await page.getByLabel("Publisher").selectOption({ label: seededPublisher.name });
    await page.getByLabel("Format").selectOption({ label: "Paperback" });
    await page.getByLabel("Maximum price (₹)").fill("450");
    const searchRequest = page.waitForRequest((request) => {
      const url = new URL(request.url());
      return url.pathname === "/api/v1/books" && url.searchParams.get("publisherId") === seededPublisher.id;
    });
    await page.getByRole("button", { name: "Apply filters" }).click();

    const apiQuery = new URL((await searchRequest).url()).searchParams;
    expect(apiQuery.get("format")).toBe("PAPERBACK");
    expect(apiQuery.get("maxPrice")).toBe("450");
    const resultsUrl = new URL(page.url());
    expect(resultsUrl.pathname).toBe("/books");
    expect(resultsUrl.searchParams.get("publisherId")).toBe(seededPublisher.id);
    expect(resultsUrl.searchParams.get("format")).toBe("PAPERBACK");
    expect(resultsUrl.searchParams.get("maxPrice")).toBe("450");

    const results = page.getByRole("region", { name: "Results" });
    const cards = results.getByRole("article");
    await expect(cards.first()).toBeVisible();
    for (const card of await cards.all()) {
      await expect(card).toContainText(seededPublisher.name);
    }
    await expectNoAxeViolations(page);

    await results.getByRole("link", { name: seededBooks.clockmakersMap.title }).click();
    await expect(page.getByRole("heading", { level: 1, name: seededBooks.clockmakersMap.title })).toBeVisible();

    await page.getByRole("link", { name: "Back to results" }).click();
    await expect(page).toHaveURL(resultsUrl.href);
    await expect(page.getByLabel("Publisher")).toHaveValue(seededPublisher.id);
    await expect(page.getByLabel("Format")).toHaveValue("PAPERBACK");
    await expect(page.getByLabel("Maximum price (₹)")).toHaveValue("450");

    await results.getByRole("link", { name: seededBooks.clockmakersMap.title }).click();
    await expect(page.getByRole("heading", { level: 1, name: seededBooks.clockmakersMap.title })).toBeVisible();
    await page.goBack();
    await expect(page).toHaveURL(resultsUrl.href);
    await expect(page.getByLabel("Publisher")).toHaveValue(seededPublisher.id);
  });
});

test.describe("product detail", () => {
  test("shows curated facts and is accessible", async ({ page }) => {
    await page.goto(`/books/${seededBooks.lanternArchive.id}`);

    await expect(page.getByRole("heading", { level: 1, name: seededBooks.lanternArchive.title })).toBeVisible();
    await expect(page.getByText("Book Worm curated rating, not a member review average")).toBeVisible();
    await expect(page.getByText("(an estimate, not a guarantee)")).toBeVisible();
    await expect(page.getByRole("region", { name: "Related books" }).getByRole("link").first()).toBeVisible();
    await expectNoAxeViolations(page);
  });

  test("an unavailable book cannot be added to the basket", async ({ page }) => {
    await page.goto(`/books/${seededBooks.orbitOfQuietStars.id}`);

    await expect(page.getByText("This book is currently unavailable and cannot be added to your basket.")).toBeVisible();
    await expect(page.getByRole("button", { name: "Add to basket" })).toHaveCount(0);
  });

  test("restricted and missing books are indistinguishable", async ({ page }) => {
    const missingId = "4e2e0000-0000-4000-8000-00000000ffff";

    const restrictedResponse = bookResponse(page, restrictedBook.id);
    await page.goto(`/books/${restrictedBook.id}`);
    expect((await restrictedResponse).status()).toBe(404);
    const restrictedHeading = page.getByRole("heading", { level: 1, name: "Book not found" });
    await expect(restrictedHeading).toBeVisible();
    const restrictedText = await page.locator("main").innerText();
    expect(restrictedText).not.toContain(restrictedBook.title);

    const missingResponse = bookResponse(page, missingId);
    await page.goto(`/books/${missingId}`);
    expect((await missingResponse).status()).toBe(404);
    await expect(page.getByRole("heading", { level: 1, name: "Book not found" })).toBeVisible();
    expect(await page.locator("main").innerText()).toBe(restrictedText);
    await expectNoAxeViolations(page);

    await page.goto(`/books?q=${encodeURIComponent(restrictedBook.title)}`);
    await expect(page.getByRole("heading", { name: "No books match your search" })).toBeVisible();
  });
});

test.describe("guest basket", () => {
  test("adds the exact server-supplied format with the entered quantity", async ({ page }) => {
    const detailResponse = bookResponse(page, seededBooks.lanternArchive.id);
    await page.goto(`/books/${seededBooks.lanternArchive.id}`);
    const book = (await (await detailResponse).json()) as ApiBookDetail;
    const paperback = book.formats.find((format) => format.format === "PAPERBACK");
    expect(paperback, "seeded paperback format").toBeDefined();
    const paperbackId = paperback!.id;

    await page.getByRole("radio", { name: /Paperback/ }).check();
    await page.getByLabel("Quantity").fill("2");
    const putResponse = page.waitForResponse(
      (response) => response.request().method() === "PUT" && new URL(response.url()).pathname.startsWith("/api/v1/cart/items/"),
    );
    await page.getByRole("button", { name: "Add to basket" }).click();

    const response = await putResponse;
    const request = response.request();
    expect(new URL(request.url()).pathname).toBe(`/api/v1/cart/items/${paperbackId}`);
    expect(request.postDataJSON()).toEqual({ quantity: 2 });
    expect(request.headers()["x-xsrf-token"]).toBeTruthy();
    expect(response.status()).toBe(200);

    const cart = (await response.json()) as ApiCart;
    const line = cart.items.find((item) => item.bookFormatId === paperbackId);
    expect(line?.quantity).toBe(2);
    const itemWord = cart.itemCount === 1 ? "item" : "items";
    await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toHaveText(
      `Basket updated: Paperback, quantity 2, ₹499.00 each, line total ₹998.00. Your basket now has ${cart.itemCount} ${itemWord}.`,
    );

    await page.reload();
    await page.getByRole("radio", { name: /Paperback/ }).check();
    await expect(page.getByText("Currently in basket: 2. The quantity you enter replaces it.")).toBeVisible();
    await expect(page.getByRole("button", { name: "Update basket quantity" })).toBeEnabled();
  });
});
