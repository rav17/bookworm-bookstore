import type { components } from "./schema";

const storageKey = "bookworm.recovery.v1";
const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const reviewTokenPattern = /^[0-9a-f]{64}$/;
const paymentMethods = ["CREDIT_CARD", "DEBIT_CARD", "UPI", "EXTERNAL_WALLET"] as const;
const mockOutcomes = ["approved", "declined", "processing", "unknown"] as const;
const returnReasons = ["DAMAGED", "DEFECTIVE", "INCORRECT"] as const;

export type UUID = string;
export type PaymentMethod = NonNullable<components["schemas"]["PaymentRequest"]["method"]>;
export type ReturnRequestReason = components["schemas"]["ReturnRequestInput"]["reason"];
export type MockOutcome = (typeof mockOutcomes)[number];

export type RecoveryOperation =
  | {
      kind: "place-order";
      key: UUID;
      reviewToken: string;
      addressId?: UUID;
    }
  | {
      kind: "payment";
      key: UUID;
      orderId: UUID;
      method: PaymentMethod;
      mockOutcome: MockOutcome;
    }
  | {
      kind: "payment";
      key: UUID;
      orderId: UUID;
      notRequired: true;
    }
  | {
      kind: "buy-again";
      key: UUID;
      orderId: UUID;
    }
  | {
      kind: "cancel-order";
      key: UUID;
      orderId: UUID;
    }
  | {
      kind: "request-return";
      key: UUID;
      orderId: UUID;
      reason: ReturnRequestReason;
      lines: components["schemas"]["ReturnRequestInput"]["lines"];
    };

export type RecoveryStore = {
  version: 1;
  memberId: UUID;
  operations: RecoveryOperation[];
};

export class RecoveryStoreError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "RecoveryStoreError";
  }
}

export function loadRecoveryStore(memberId: UUID): RecoveryStore {
  assertUuid(memberId, "memberId");
  const store = readStore();
  if (!store) {
    return { version: 1, memberId, operations: [] };
  }
  if (store.memberId !== memberId) {
    throw new RecoveryStoreError("Submission recovery data belongs to a different member.");
  }
  return store;
}

export function saveRecoveryOperation(memberId: UUID, operation: RecoveryOperation): RecoveryStore {
  assertUuid(memberId, "memberId");
  if (!isRecoveryOperation(operation)) {
    throw new RecoveryStoreError("Submission recovery operation is invalid.");
  }

  const current = readStore();
  if (current && current.memberId !== memberId) {
    throw new RecoveryStoreError("Submission recovery data belongs to a different member.");
  }

  const operations = current?.operations ?? [];
  const existing = operations.find((entry) => entry.kind === operation.kind && entry.key === operation.key);
  if (existing) {
    if (!sameOperation(existing, operation)) {
      throw new RecoveryStoreError("An existing submission key cannot be changed.");
    }
    if (!current) {
      throw new RecoveryStoreError("Submission recovery data disappeared during the update.");
    }
    return current;
  }

  const next: RecoveryStore = {
    version: 1,
    memberId,
    operations: [...operations, operation],
  };
  writeStore(next);
  return next;
}

export function removeRecoveryOperation(memberId: UUID, key: UUID): void {
  assertUuid(memberId, "memberId");
  assertUuid(key, "key");
  const current = readStore();
  if (!current || current.memberId !== memberId) {
    return;
  }

  const operations = current.operations.filter((operation) => operation.key !== key);
  if (operations.length === current.operations.length) {
    return;
  }
  if (operations.length === 0) {
    removeStore();
    return;
  }
  writeStore({ ...current, operations });
}

export function removeRecoveryForMember(memberId: UUID): void {
  assertUuid(memberId, "memberId");
  const current = readStore();
  if (current?.memberId === memberId) {
    removeStore();
  }
}

export function isRecoveryStore(value: unknown): value is RecoveryStore {
  if (!isRecord(value) || !hasOnlyKeys(value, ["version", "memberId", "operations"])) {
    return false;
  }
  return (
    value.version === 1 &&
    isUuid(value.memberId) &&
    Array.isArray(value.operations) &&
    value.operations.every(isRecoveryOperation)
  );
}

function readStore(): RecoveryStore | null {
  let raw: string | null;
  try {
    raw = getStorage().getItem(storageKey);
  } catch {
    throw new RecoveryStoreError("Unable to read submission recovery data.");
  }
  if (raw === null) {
    return null;
  }

  let value: unknown;
  try {
    value = JSON.parse(raw);
  } catch {
    throw new RecoveryStoreError("Submission recovery data is not valid JSON.");
  }
  if (!isRecoveryStore(value)) {
    throw new RecoveryStoreError("Submission recovery data has an unsupported or invalid structure.");
  }
  return value;
}

function writeStore(store: RecoveryStore): void {
  try {
    getStorage().setItem(storageKey, JSON.stringify(store));
  } catch {
    throw new RecoveryStoreError("Unable to write submission recovery data.");
  }
}

function removeStore(): void {
  try {
    getStorage().removeItem(storageKey);
  } catch {
    throw new RecoveryStoreError("Unable to remove submission recovery data.");
  }
}

function getStorage(): Storage {
  if (typeof window === "undefined") {
    throw new RecoveryStoreError("Submission recovery storage is available only in a browser.");
  }
  return window.localStorage;
}

function assertUuid(value: string, field: string): void {
  if (!isUuid(value)) {
    throw new RecoveryStoreError(`${field} must be a UUID.`);
  }
}

function isUuid(value: unknown): value is UUID {
  return typeof value === "string" && uuidPattern.test(value);
}

function isRecoveryOperation(value: unknown): value is RecoveryOperation {
  if (!isRecord(value) || !isUuid(value.key) || typeof value.kind !== "string") {
    return false;
  }

  if (value.kind === "place-order") {
    return (
      hasOnlyKeys(value, ["kind", "key", "reviewToken", "addressId"]) &&
      typeof value.reviewToken === "string" &&
      reviewTokenPattern.test(value.reviewToken) &&
      (value.addressId === undefined || isUuid(value.addressId))
    );
  }

  if (value.kind === "payment") {
    if (!isUuid(value.orderId)) {
      return false;
    }
    if (value.notRequired === true) {
      return hasOnlyKeys(value, ["kind", "key", "orderId", "notRequired"]);
    }
    return (
      hasOnlyKeys(value, ["kind", "key", "orderId", "method", "mockOutcome"]) &&
      typeof value.method === "string" &&
      paymentMethods.some((method) => method === value.method) &&
      typeof value.mockOutcome === "string" &&
      mockOutcomes.some((outcome) => outcome === value.mockOutcome)
    );
  }

  if (value.kind === "buy-again" || value.kind === "cancel-order") {
    return hasOnlyKeys(value, ["kind", "key", "orderId"]) && isUuid(value.orderId);
  }

  if (
    value.kind !== "request-return" ||
    !hasOnlyKeys(value, ["kind", "key", "orderId", "reason", "lines"]) ||
    !isUuid(value.orderId) ||
    typeof value.reason !== "string" ||
    !returnReasons.some((reason) => reason === value.reason) ||
    !Array.isArray(value.lines) ||
    value.lines.length < 1 ||
    value.lines.length > 100
  ) {
    return false;
  }

  const seenFormatIds = new Set<string>();
  return value.lines.every((line) => {
    if (
      !isRecord(line) ||
      !hasOnlyKeys(line, ["bookFormatId", "quantity"]) ||
      !isUuid(line.bookFormatId) ||
      typeof line.quantity !== "number" ||
      !Number.isInteger(line.quantity) ||
      line.quantity < 1 ||
      line.quantity > 2147483647 ||
      seenFormatIds.has(line.bookFormatId)
    ) {
      return false;
    }
    seenFormatIds.add(line.bookFormatId);
    return true;
  });
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function hasOnlyKeys(value: Record<string, unknown>, allowedKeys: string[]): boolean {
  return Object.keys(value).every((key) => allowedKeys.includes(key));
}

function sameOperation(left: RecoveryOperation, right: RecoveryOperation): boolean {
  return JSON.stringify(left) === JSON.stringify(right);
}
