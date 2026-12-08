import { randomUUID } from "node:crypto";
import { test as base, expect } from "@playwright/test";

type MemberIdentity = {
  password: string;
  username: string;
};

type E2eFixtures = {
  memberIdentity: MemberIdentity;
};

export const test = base.extend<E2eFixtures>({
  // Playwright requires an object pattern here even when no other fixtures are needed.
  // eslint-disable-next-line no-empty-pattern
  memberIdentity: async ({}, applyFixture) => {
    const suffix = randomUUID().replaceAll("-", "").slice(0, 12);
    await applyFixture({
      username: `e2e${suffix}`,
      password: `E2e-${suffix}-Safe-Password-12345`,
    });
  },
});

/** Entitlement-only title inserted by e2e/environment.ps1 into the run-owned database only. */
export const restrictedBook = {
  id: "4e2e0000-0000-4000-8000-000000000001",
  title: "E2E Restricted Edition",
} as const;

/** Public titles from the normal catalogue demo-data migration (V4). */
export const seededBooks = {
  lanternArchive: { id: "40000000-0000-0000-0000-000000000001", title: "The Lantern Archive" },
  orbitOfQuietStars: { id: "40000000-0000-0000-0000-000000000002", title: "Orbit of Quiet Stars" },
  clockmakersMap: { id: "40000000-0000-0000-0000-000000000003", title: "The Clockmaker's Map" },
} as const;

export const seededPublisher = { id: "20000000-0000-0000-0000-000000000001", name: "Cedar House Press" } as const;

export { expect };
