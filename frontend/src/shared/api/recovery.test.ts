import { afterEach, describe, expect, it, vi } from "vitest";
import {
  loadRecoveryStore,
  removeRecoveryForMember,
  saveRecoveryOperation,
  type RecoveryOperation,
} from "./recovery";

const memberId = "10000000-0000-0000-0000-000000000001";
const otherMemberId = "10000000-0000-0000-0000-000000000002";
const operation: RecoveryOperation = {
  kind: "place-order",
  key: "20000000-0000-0000-0000-000000000001",
  reviewToken: "a".repeat(64),
  addressId: "30000000-0000-0000-0000-000000000001",
};

afterEach(() => {
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("member-scoped recovery storage", () => {
  it("retrieves a saved operation under the same member and key", () => {
    saveRecoveryOperation(memberId, operation);

    expect(loadRecoveryStore(memberId)).toEqual({
      version: 1,
      memberId,
      operations: [operation],
    });
  });

  it("rejects access from another member and removes only the owner's records", () => {
    saveRecoveryOperation(memberId, operation);

    expect(() => loadRecoveryStore(otherMemberId)).toThrow("belongs to a different member");
    removeRecoveryForMember(otherMemberId);
    expect(localStorage.length).toBe(1);

    removeRecoveryForMember(memberId);
    expect(localStorage.length).toBe(0);
  });

  it("persists only the supported recovery fields", () => {
    saveRecoveryOperation(memberId, operation);

    const stored = localStorage.getItem("bookworm.recovery.v1");
    expect(stored).toContain(operation.key);
    expect(stored).not.toContain("password");
    expect(stored).not.toContain("XSRF-TOKEN");
    expect(stored).not.toContain("payment-token");
  });

  it("surfaces browser storage failures", () => {
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new DOMException("blocked");
    });

    expect(() => saveRecoveryOperation(memberId, operation)).toThrow(
      "Unable to write submission recovery data.",
    );
  });
});
