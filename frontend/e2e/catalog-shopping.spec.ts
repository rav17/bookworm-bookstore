import AxeBuilder from "@axe-core/playwright";
import type { Page } from "@playwright/test";
import type { components } from "../src/shared/api/schema";
import { expect, restrictedBook, seededBooks, seededPublisher, test } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiCart = components["schemas"]["Cart"];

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
