import type { components } from "../src/shared/api/schema";
import { expect, lowStockBook, seededBooks, test } from "./fixtures";

type ApiBookDetail = components["schemas"]["BookDetail"];
type ApiCart = components["schemas"]["Cart"];

async function registerAccount(
  page: import("@playwright/test").Page,
  username: string,
  password: string,
) {
  await page.goto("/register");
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("status")).toContainText(/account was created/i);
  await expect(page.getByRole("link", { name: "Go to sign in" })).toBeVisible();
}

async function signIn(
  page: import("@playwright/test").Page,
  username: string,
  password: string,
) {
  await page.goto("/sign-in");
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(
    page.getByRole("banner").getByText(`Signed in as ${username}`, { exact: true }),
  ).toBeVisible();
}

async function readCart(page: import("@playwright/test").Page): Promise<ApiCart> {
  const response = await page.request.get(new URL("/api/v1/cart", page.url()).toString());
  expect(response.ok()).toBeTruthy();
  return (await response.json()) as ApiCart;
}

async function clearBasket(page: import("@playwright/test").Page) {
  await page.goto("/cart");
  await expect(page.getByRole("heading", { name: "Your basket", exact: true })).toBeVisible();
  const removeButtons = page.getByRole("button", { name: /^Remove / });
  while (await removeButtons.count() > 0) {
    const count = await removeButtons.count();
    await removeButtons.first().click();
    await expect(removeButtons).toHaveCount(count - 1);
  }
}

async function addPaperback(
  page: import("@playwright/test").Page,
  quantity: number,
  bookId: string = seededBooks.lanternArchive.id,
) {
  const detailResponse = page.waitForResponse(
    (response) =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname === `/api/v1/books/${bookId}`,
  );
  await page.goto(`/books/${bookId}`);
  const book = (await (await detailResponse).json()) as ApiBookDetail;
  const paperback = book.formats.find((format) => format.format === "PAPERBACK");
  expect(paperback).toBeDefined();

  await page.getByRole("radio", { name: /Paperback/ }).check();
  await page.getByLabel("Quantity").fill(String(quantity));
  await page.getByRole("button", { name: "Add to basket" }).click();
  await expect(page.getByRole("status").filter({ hasText: "Basket updated" })).toBeVisible();
  return paperback!.id;
}

test.describe("authentication and session privacy", () => {
  test("registration stays guest; sign-in transfers the guest basket once and survives reload", async ({
    page,
    memberIdentity,
  }) => {
    const paperbackId = await addPaperback(page, 2);
    expect((await readCart(page)).itemCount).toBe(2);

    await registerAccount(page, memberIdentity.username, memberIdentity.password);
    const guestProfile = await page.request.get(new URL("/api/v1/members/me", page.url()).toString());
    expect(guestProfile.status()).toBe(401);
    await page.getByRole("link", { name: "Go to sign in" }).click();
    await page.getByLabel("Username").fill(memberIdentity.username);
    await page.getByLabel("Password").fill(memberIdentity.password);
    const signInResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "POST" &&
        new URL(response.url()).pathname === "/api/v1/auth/session",
    );
    await page.getByRole("button", { name: "Sign in" }).click();
    expect((await signInResponse).status()).toBe(200);
    await expect(
      page.getByRole("banner").getByText(`Signed in as ${memberIdentity.username}`, { exact: true }),
    ).toBeVisible();

    const merged = await readCart(page);
    expect(merged.itemCount).toBe(2);
    expect(merged.items).toContainEqual(expect.objectContaining({ bookFormatId: paperbackId, quantity: 2 }));

    await page.reload();
    await expect(
      page.getByRole("banner").getByText(`Signed in as ${memberIdentity.username}`, { exact: true }),
    ).toBeVisible();
    expect((await readCart(page)).itemCount).toBe(2);
  });

  test("sign-in retains an unavailable merged quantity so the member can correct it", async ({
    page,
    shoppingMember,
  }) => {
    await signIn(page, shoppingMember.username, shoppingMember.password);
    await clearBasket(page);

    const paperbackId = await addPaperback(page, 8, lowStockBook.id);
    expect(paperbackId).toBe(lowStockBook.formatId);
    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page.getByRole("link", { name: "Sign in" })).toBeVisible();
    await addPaperback(page, 8, lowStockBook.id);

    const signInResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "POST" &&
        new URL(response.url()).pathname === "/api/v1/auth/session",
    );
    await page.goto("/sign-in");
    await page.getByLabel("Username").fill(shoppingMember.username);
    await page.getByLabel("Password").fill(shoppingMember.password);
    await page.getByRole("button", { name: "Sign in" }).click();
    expect((await signInResponse).status()).toBe(200);
    await expect(page.getByRole("banner").getByText(`Signed in as ${shoppingMember.username}`)).toBeVisible();

    await page.goto("/cart");
    const merged = await readCart(page);
    expect(merged.itemCount).toBe(16);
    expect(merged.items).toContainEqual(expect.objectContaining({
      bookFormatId: paperbackId,
      quantity: 16,
      available: false,
    }));

    const paperbackLine = page.getByRole("article", { name: "PAPERBACK basket line" });
    await expect(paperbackLine.getByLabel("Quantity for PAPERBACK")).toHaveValue("16");
    await expect(paperbackLine.getByText("This quantity is currently unavailable.")).toBeVisible();
    await expect(page.getByText("Correct or remove unavailable lines before checkout.")).toBeVisible();

    await page.reload();
    expect((await readCart(page)).itemCount).toBe(16);
    await expect(paperbackLine.getByLabel("Quantity for PAPERBACK")).toHaveValue("16");

    await paperbackLine.getByLabel("Quantity for PAPERBACK").fill("12");
    const quantityUpdate = page.waitForResponse(
      (response) =>
        response.request().method() === "PUT" &&
        new URL(response.url()).pathname === `/api/v1/cart/items/${paperbackId}`,
    );
    await paperbackLine.getByRole("button", { name: "Update PAPERBACK quantity" }).click();
    expect((await quantityUpdate).ok()).toBeTruthy();
    await expect(paperbackLine.getByLabel("Quantity for PAPERBACK")).toHaveValue("12");
    const corrected = await readCart(page);
    expect(corrected.itemCount).toBe(12);
    expect(corrected.items).toContainEqual(expect.objectContaining({
      bookFormatId: paperbackId,
      quantity: 12,
      available: true,
    }));
    await expect(paperbackLine.getByText("This quantity is currently unavailable.")).toHaveCount(0);
    await clearBasket(page);
  });

  test("sign-out, account switching, expiry, Back and delayed session responses do not restore an old identity", async ({
    page,
    shoppingMember,
    secondMemberIdentity,
  }) => {
    await signIn(page, shoppingMember.username, shoppingMember.password);
    await page.goto("/books");

    let delayNextProfile = false;
    let releaseProfileResponse: () => void = () => undefined;
    let profileRequestDelayed: () => void = () => undefined;
    const responseGate = new Promise<void>((resolve) => {
      releaseProfileResponse = resolve;
    });
    const delayedRequest = new Promise<void>((resolve) => {
      profileRequestDelayed = resolve;
    });
    await page.route("**/api/v1/members/me", async (route) => {
      const response = await route.fetch();
      if (delayNextProfile) {
        delayNextProfile = false;
        profileRequestDelayed();
        await responseGate;
      }
      await route.fulfill({ response });
    });

    delayNextProfile = true;
    await page.getByRole("button", { name: "Sign out" }).click();
    await delayedRequest;
    await expect(page.getByRole("link", { name: "Sign in" })).toBeVisible();
    await expect(page.getByText(`Signed in as ${shoppingMember.username}`)).toHaveCount(0);
    releaseProfileResponse();
    await expect(page.getByText(`Signed in as ${shoppingMember.username}`)).toHaveCount(0);

    await page.goBack();
    await expect(page.getByRole("link", { name: "Sign in" })).toBeVisible();
    await expect(page.getByText(`Signed in as ${shoppingMember.username}`)).toHaveCount(0);

    await signIn(page, secondMemberIdentity.username, secondMemberIdentity.password);
    await page.context().clearCookies();
    await page.reload();
    await expect(page.getByRole("link", { name: "Sign in" })).toBeVisible();
    await expect(page.getByText(`Signed in as ${secondMemberIdentity.username}`)).toHaveCount(0);
  });
});
