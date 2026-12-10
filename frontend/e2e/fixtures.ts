import { randomUUID } from "node:crypto";
import { test as base, expect } from "@playwright/test";

type MemberIdentity = {
  password: string;
  username: string;
};

type E2eFixtures = {
  memberIdentity: MemberIdentity;
};

type WorkerFixtures = {
  shoppingMember: MemberIdentity;
  secondMemberIdentity: MemberIdentity;
};

export const test = base.extend<E2eFixtures, WorkerFixtures>({
  // Playwright requires an object pattern here even when no other fixtures are needed.
  // eslint-disable-next-line no-empty-pattern
  memberIdentity: async ({}, applyFixture) => {
    const suffix = randomUUID().replaceAll("-", "").slice(0, 12);
    await applyFixture({
      username: `e2e${suffix}`,
      password: `E2e-${suffix}-Safe-Password-12345`,
    });
  },
  shoppingMember: [async ({ browser }, applyFixture) => {
    const identity = createMemberIdentity("shopping");
    await registerWorkerMember(browser, identity);
    await applyFixture(identity);
  }, { scope: "worker" }],
  secondMemberIdentity: [async ({ browser }, applyFixture) => {
    const identity = createMemberIdentity("owner");
    await registerWorkerMember(browser, identity);
    await applyFixture(identity);
  }, { scope: "worker" }],
});

function createMemberIdentity(role: "shopping" | "owner"): MemberIdentity {
  const suffix = process.env.BOOKWORM_E2E_RUN_ID?.slice(0, 12);
  if (!suffix) {
    throw new Error("The shared E2E account requires a run ID from global setup.");
  }
  return {
    username: `e2e${suffix}${role}`,
    password: `E2e-${suffix}-${role}-Worker-Password-12345`,
  };
}

async function registerWorkerMember(
  browser: import("@playwright/test").Browser,
  identity: MemberIdentity,
) {
  const page = await browser.newPage();
  try {
    await page.goto("/sign-in");
    await page.getByLabel("Username").fill(identity.username);
    await page.getByLabel("Password").fill(identity.password);
    const signInResponse = page.waitForResponse(
      (response) =>
        response.request().method() === "POST" &&
        new URL(response.url()).pathname === "/api/v1/auth/session",
    );
    await page.getByRole("button", { name: "Sign in" }).click();
    const response = await signInResponse;
    if (response.ok()) {
      return;
    }
    if (response.status() !== 401) {
      throw new Error(`Could not check the shared E2E account (HTTP ${response.status()}).`);
    }

    await page.goto("/register");
    await page.getByLabel("Username").fill(identity.username);
    await page.getByLabel("Password").fill(identity.password);
    await page.getByRole("button", { name: "Create account" }).click();
    await expect(page.getByRole("status")).toContainText(/account was created/i);
  } finally {
    await page.close();
  }
}

/** Entitlement-only title inserted by e2e/environment.ps1 into the run-owned database only. */
export const restrictedBook = {
  id: "4e2e0000-0000-4000-8000-000000000001",
  title: "E2E Restricted Edition",
} as const;

/** Public zero-price format used only by the run-owned database for zero-payable checkout. */
export const zeroPayableBook = {
  id: "4e2e0000-0000-4000-8000-000000000003",
  formatId: "4e2e0000-0000-4000-8000-000000000004",
  title: "E2E Zero Payable Book",
} as const;

/** Public low-stock format used only by the run-owned database for basket-merge coverage. */
export const lowStockBook = {
  id: "4e2e0000-0000-4000-8000-000000000005",
  formatId: "4e2e0000-0000-4000-8000-000000000006",
  title: "E2E Low-Stock Merge Book",
} as const;

/** Public titles from the normal catalogue demo-data migration (V4). */
export const seededBooks = {
  lanternArchive: { id: "40000000-0000-0000-0000-000000000001", title: "The Lantern Archive" },
  orbitOfQuietStars: { id: "40000000-0000-0000-0000-000000000002", title: "Orbit of Quiet Stars" },
  clockmakersMap: { id: "40000000-0000-0000-0000-000000000003", title: "The Clockmaker's Map" },
} as const;

export const seededPublisher = { id: "20000000-0000-0000-0000-000000000001", name: "Cedar House Press" } as const;

export { expect };
