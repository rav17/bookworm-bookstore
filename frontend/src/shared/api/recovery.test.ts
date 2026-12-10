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
const zeroPayablePayment: RecoveryOperation = {
  kind: "payment",
  key: "20000000-0000-0000-0000-000000000002",
  orderId: "30000000-0000-0000-0000-000000000003",
  notRequired: true,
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

  it("allows identical same-key replay but rejects changed instructions", () => {
    saveRecoveryOperation(memberId, operation);
    const replay = saveRecoveryOperation(memberId, operation);

    expect(replay.operations).toEqual([operation]);
    expect(() =>
      saveRecoveryOperation(memberId, {
        ...operation,
        reviewToken: "b".repeat(64),
      }),
    ).toThrow("An existing submission key cannot be changed.");
    expect(loadRecoveryStore(memberId).operations).toEqual([operation]);
  });

  it("rejects unsupported versions and malformed recovery operations", () => {
    localStorage.setItem("bookworm.recovery.v1", JSON.stringify({
      version: 2,
      memberId,
      operations: [operation],
    }));
    expect(() => loadRecoveryStore(memberId)).toThrow(
      "Submission recovery data has an unsupported or invalid structure.",
    );

    localStorage.setItem("bookworm.recovery.v1", JSON.stringify({
      version: 1,
      memberId,
      operations: [{ ...operation, password: "must-not-be-accepted" }],
    }));
    expect(() => loadRecoveryStore(memberId)).toThrow(
      "Submission recovery data has an unsupported or invalid structure.",
    );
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

  it("persists a bodyless zero-payable payment intent without mock details", () => {
    saveRecoveryOperation(memberId, zeroPayablePayment);

    expect(loadRecoveryStore(memberId).operations).toContainEqual(zeroPayablePayment);
    const stored = localStorage.getItem("bookworm.recovery.v1") ?? "";
    expect(stored).toContain('"notRequired":true');
    expect(stored).not.toContain('"method"');
    expect(stored).not.toContain('"mockOutcome"');
    expect(stored).not.toContain('"token"');
  });

  it("rejects zero-payable recovery records containing mock payment details", () => {
    localStorage.setItem("bookworm.recovery.v1", JSON.stringify({
      version: 1,
      memberId,
      operations: [{ ...zeroPayablePayment, method: "UPI" }],
    }));

    expect(() => loadRecoveryStore(memberId)).toThrow(
      "Submission recovery data has an unsupported or invalid structure.",
    );
  });

  it("surfaces browser storage failures", () => {
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new DOMException("blocked");
    });

    expect(() => saveRecoveryOperation(memberId, operation)).toThrow(
      "Unable to write submission recovery data.",
    );
  });

  it("surfaces browser storage read failures", () => {
    vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new DOMException("blocked");
    });

    expect(() => loadRecoveryStore(memberId)).toThrow(
      "Unable to read submission recovery data.",
    );
  });
});
