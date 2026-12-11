import type { components } from "../src/shared/api/schema";
import { expect, seededBooks, test } from "./fixtures";

type BookSummary = components["schemas"]["BookSummary"];

function summary(id: string, title: string): BookSummary {
  return {
    id,
    title,
    authors: ["Recommendation Test Author"],
    publisherName: "Recommendation Test Press",
    startingPrice: { amount: 199, currency: "INR" },
    available: true,
  };
}

async function signIn(page: import("@playwright/test").Page, username: string, password: string) {
  await page.goto("/sign-in");
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("banner").getByText(`Signed in as ${username}`, { exact: true })).toBeVisible();
}

async function registerAccount(page: import("@playwright/test").Page, username: string, password: string) {
  await page.goto("/register");
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("status")).toContainText(/account was created/i);
  await signIn(page, username, password);
}

async function readJson(page: import("@playwright/test").Page, path: string): Promise<unknown> {
  const response = await page.request.get(new URL(path, page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return response.json();
}

test.describe("member recommendations", () => {
  test("shows the current member's ordered results and supports keyboard detail navigation", async ({
    page,
    shoppingMember,
  }) => {
    await page.route("**/api/v1/members/me/recommendations", (route) => route.fulfill({
      json: {
        items: [
          summary(seededBooks.lanternArchive.id, "First member suggestion"),
          summary(seededBooks.orbitOfQuietStars.id, "Second member suggestion"),
        ],
      },
    }));
    await signIn(page, shoppingMember.username, shoppingMember.password);
    await expect(page.getByRole("link", { name: "Recommendations" })).toBeVisible();
    await page.goto("/recommendations");

    const list = page.getByRole("list", { name: "Your recommendations" });
    await expect(list.getByRole("link").nth(0)).toHaveText("First member suggestion");
    const second = list.getByRole("link", { name: "Second member suggestion" });
    await expect(second).toHaveAttribute("href", `/books/${seededBooks.orbitOfQuietStars.id}`);
    await second.focus();
    await page.keyboard.press("Enter");
    await expect(page.getByRole("heading", { level: 1, name: seededBooks.orbitOfQuietStars.title })).toBeVisible();
  });

  test("does not request private results for a guest opening the route directly", async ({ page }) => {
    let recommendationRequests = 0;
    await page.route("**/api/v1/members/me/recommendations", async (route) => {
      recommendationRequests += 1;
      await route.continue();
    });
    await page.goto("/recommendations");

    await expect(page.getByRole("heading", { name: "Sign in to view your recommendations" })).toBeVisible();
    await expect(page.getByRole("main").getByRole("link", { name: "Sign in" })).toBeVisible();
    expect(recommendationRequests).toBe(0);
  });

  test("does not restore a signed-out member's titles after browser Back", async ({ page, shoppingMember }) => {
    await page.route("**/api/v1/members/me/recommendations", (route) => route.fulfill({
      json: {
        items: [summary(seededBooks.lanternArchive.id, "Private member suggestion")],
      },
    }));
    await signIn(page, shoppingMember.username, shoppingMember.password);
    await page.goto("/recommendations");
    await expect(page.getByRole("link", { name: "Private member suggestion" })).toBeVisible();
    await page.getByRole("link", { name: "Private member suggestion" }).click();
    await expect(page.getByRole("heading", { level: 1, name: seededBooks.lanternArchive.title })).toBeVisible();

    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page.getByRole("navigation", { name: "Main" }).getByRole("link", { name: "Sign in" }))
      .toBeVisible();
    await page.goBack();

    await expect(page.getByRole("heading", { name: "Sign in to view your recommendations" })).toBeVisible();
    await expect(page.getByText("Private member suggestion")).toHaveCount(0);
  });

  test("ignores member A's delayed response after member B signs in", async ({
    page,
    shoppingMember,
    secondMemberIdentity,
  }) => {
    let responseForB = false;
    let delayMemberA = true;
    let requestStarted: (() => void) | undefined;
    let releaseMemberA: (() => void) | undefined;
    const memberARequest = new Promise<void>((resolve) => {
      requestStarted = resolve;
    });
    const memberAResponseGate = new Promise<void>((resolve) => {
      releaseMemberA = resolve;
    });
    await page.route("**/api/v1/members/me/recommendations", async (route) => {
      if (!responseForB && delayMemberA) {
        delayMemberA = false;
        requestStarted?.();
        await memberAResponseGate;
        await route.fulfill({
          json: { items: [summary(seededBooks.lanternArchive.id, "Member A recommendation")] },
        });
        return;
      }
      await route.fulfill({
        json: {
          items: responseForB
            ? [summary(seededBooks.clockmakersMap.id, "Member B recommendation")]
            : [summary(seededBooks.lanternArchive.id, "Member A recommendation")],
        },
      });
    });

    await signIn(page, shoppingMember.username, shoppingMember.password);
    await page.goto("/recommendations");
    await memberARequest;
    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page.getByRole("main").getByRole("link", { name: "Sign in" })).toBeVisible();
    await signIn(page, secondMemberIdentity.username, secondMemberIdentity.password);
    responseForB = true;
    await page.goto("/recommendations");

    await expect(page.getByText("Member B recommendation")).toBeVisible();
    await expect(page.getByText("Member A recommendation")).toHaveCount(0);
    releaseMemberA?.();
    await expect(page.getByText("Member B recommendation")).toBeVisible();
    await expect(page.getByText("Member A recommendation")).toHaveCount(0);
  });

  test("renders the real curated fallback and leaves the public home, basket, and orders unchanged", async ({
    page,
    memberIdentity,
  }) => {
    await registerAccount(page, memberIdentity.username, memberIdentity.password);
    const homeBefore = await readJson(page, "/api/v1/home");
    const basketBefore = await readJson(page, "/api/v1/cart");
    const ordersBefore = await readJson(page, "/api/v1/orders?page=0&size=20");

    const recommendationsResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/api/v1/members/me/recommendations",
    );
    await page.goto("/recommendations");
    const response = await recommendationsResponse;
    expect(response.ok()).toBeTruthy();
    const body = await response.json() as { items: BookSummary[] };
    expect(body.items.length).toBeGreaterThan(0);

    const list = page.getByRole("list", { name: "Your recommendations" });
    expect(await list.getByRole("link").allTextContents()).toEqual(body.items.map((book) => book.title));
    await expect(page.getByText(/may reflect eligible order history or curated picks/i)).toBeVisible();
    const firstSuggestion = list.getByRole("link").first();
    await firstSuggestion.focus();
    await page.keyboard.press("Enter");
    await expect(page.getByRole("heading", { level: 1, name: body.items[0].title })).toBeVisible();

    await page.goto("/");
    await expect(page.getByRole("heading", { level: 1, name: "Find your next book" })).toBeVisible();
    expect(await readJson(page, "/api/v1/home")).toEqual(homeBefore);
    expect(await readJson(page, "/api/v1/cart")).toEqual(basketBefore);
    expect(await readJson(page, "/api/v1/orders?page=0&size=20")).toEqual(ordersBefore);
  });
});
