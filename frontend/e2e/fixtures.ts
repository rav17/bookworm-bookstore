import { execFileSync } from "node:child_process";
import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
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
  operationsMember: MemberIdentity;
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
  operationsMember: [async ({ browser }, applyFixture) => {
    const identity = createMemberIdentity("operations");
    await registerWorkerMember(browser, identity);
    grantOperationsRole(identity.username);
    await applyFixture(identity);
  }, { scope: "worker" }],
});

function createMemberIdentity(role: "shopping" | "owner" | "operations"): MemberIdentity {
  const suffix = process.env.BOOKWORM_E2E_RUN_ID?.slice(0, 12);
  if (!suffix) {
    throw new Error("The shared E2E account requires a run ID from global setup.");
  }
  return {
    username: `e2e${suffix}${role}`,
    password: `E2e-${suffix}-${role}-Worker-Password-12345`,
  };
}

type E2eRunState = {
  RunId: string;
  ContainerName: string;
};

export function assertRunOwnedOperationsContext(): void {
  const runId = process.env.BOOKWORM_E2E_RUN_ID;
  if (!runId || !/^[a-f0-9]{32}$/.test(runId)) {
    throw new Error("Operations fixtures require the active generated E2E run ID.");
  }

  const statePath = fileURLToPath(new URL("./.state/run.json", import.meta.url));
  let state: unknown;
  try {
    const stateText = readFileSync(statePath, "utf8").replace(/^\uFEFF/, "");
    state = JSON.parse(stateText);
  } catch (error) {
    throw new Error(
      `Could not read the active E2E run state before an operations action: ${
        error instanceof Error ? error.message : "unknown state-file error"
      }`,
      { cause: error },
    );
  }
  if (!isE2eRunState(state) || state.RunId !== runId || state.ContainerName !== `bw-e2e-${runId}`) {
    throw new Error("E2E run state does not match the active run-owned PostgreSQL container.");
  }

  const isRunning = execFileSync(
    "podman",
    ["inspect", "--format", "{{.State.Running}}", state.ContainerName],
    { encoding: "utf8" },
  ).trim();
  if (isRunning !== "true") {
    throw new Error("The active E2E PostgreSQL container is not running; refusing operations access.");
  }
}

function isE2eRunState(value: unknown): value is E2eRunState {
  return typeof value === "object" && value !== null &&
    "RunId" in value && typeof value.RunId === "string" &&
    "ContainerName" in value && typeof value.ContainerName === "string";
}

function grantOperationsRole(username: string): void {
  assertRunOwnedOperationsContext();
  if (!/^e2e[a-f0-9]{12}operations$/.test(username)) {
    throw new Error("The operations identity does not match the current run's generated account format.");
  }

  const runId = process.env.BOOKWORM_E2E_RUN_ID;
  if (!runId) {
    throw new Error("Operations fixtures require the active generated E2E run ID.");
  }
  const databaseName = `bw_e2e_${runId.slice(0, 16)}`;
  const query = [
    "INSERT INTO member_account_role (member_id, role_code)",
    "SELECT id, 'ADMIN' FROM member_account WHERE username = :'member_username'",
    "ON CONFLICT DO NOTHING;",
    "SELECT count(*) FROM member_account_role",
    "WHERE role_code = 'ADMIN' AND member_id =",
    "(SELECT id FROM member_account WHERE username = :'member_username');",
  ].join(" ");
  const grantedCount = execFileSync(
    "podman",
    [
      "exec",
      "--interactive",
      `bw-e2e-${runId}`,
      "psql",
      "--quiet",
      "--no-psqlrc",
      "--tuples-only",
      "--no-align",
      "--set",
      "ON_ERROR_STOP=1",
      "--set",
      `member_username=${username}`,
      "--username",
      "bookworm_app",
      "--dbname",
      databaseName,
    ],
    { encoding: "utf8", input: `${query}\n` },
  ).trim();
  if (grantedCount !== "1") {
    throw new Error("The run-owned operations account could not be granted ADMIN authority.");
  }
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

/** Public digital/physical title with ample stock, used only by the run-owned lifecycle journeys. */
export const lifecycleBook = {
  id: "4e2e0000-0000-4000-8000-000000000007",
  title: "E2E Lifecycle Edition",
} as const;

/** Public titles from the normal catalogue demo-data migration (V4). */
export const seededBooks = {
  lanternArchive: { id: "40000000-0000-0000-0000-000000000001", title: "The Lantern Archive" },
  orbitOfQuietStars: { id: "40000000-0000-0000-0000-000000000002", title: "Orbit of Quiet Stars" },
  clockmakersMap: { id: "40000000-0000-0000-0000-000000000003", title: "The Clockmaker's Map" },
} as const;

export const seededPublisher = { id: "20000000-0000-0000-0000-000000000001", name: "Cedar House Press" } as const;

export { expect };
