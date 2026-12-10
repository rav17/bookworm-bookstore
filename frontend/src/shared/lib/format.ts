import type { components } from "../api/schema";

type Price = components["schemas"]["Price"];

const formatLabels: Record<string, string> = {
  AUDIOBOOK: "Audiobook",
  EBOOK: "eBook",
  HARDCOVER: "Hardcover",
  PAPERBACK: "Paperback",
};

/** Catalogue format codes currently offered for filtering; unknown server codes still display safely. */
export const knownFormatCodes = Object.keys(formatLabels);

export function formatLabel(code: string): string {
  return formatLabels[code] ?? code;
}

export function formatPrice(price: Price): string {
  try {
    return new Intl.NumberFormat("en-IN", { style: "currency", currency: price.currency }).format(price.amount);
  } catch {
    return `${price.amount.toFixed(2)} ${price.currency}`;
  }
}

export function formatAuthors(authors: readonly string[]): string {
  return authors.length > 0 ? authors.join(", ") : "Author not listed";
}

export function formatCount(value: number): string {
  return new Intl.NumberFormat("en-IN").format(value);
}

const isoDatePattern = /^\d{4}-\d{2}-\d{2}$/;

/** Formats a calendar date (YYYY-MM-DD) without shifting it into the viewer's time zone. */
export function formatCalendarDate(value: string): string | null {
  if (!isoDatePattern.test(value)) {
    return null;
  }
  const date = new Date(`${value}T00:00:00Z`);
  if (Number.isNaN(date.getTime())) {
    return null;
  }
  return new Intl.DateTimeFormat("en-IN", { dateStyle: "long", timeZone: "UTC" }).format(date);
}

export function formatDateTime(value: string): string | null {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return null;
  }
  return new Intl.DateTimeFormat("en-IN", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "UTC",
  }).format(date);
}

const languageNames = new Intl.DisplayNames(["en"], { type: "language", fallback: "code" });

export function languageLabel(code: string): string {
  try {
    return languageNames.of(code) ?? code;
  } catch {
    return code;
  }
}

const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: string): boolean {
  return uuidPattern.test(value);
}

/** Accept only same-application relative paths, rejecting protocol-relative and absolute URLs. */
export function safeInternalPath(value: unknown): string | null {
  if (typeof value !== "string" || !value.startsWith("/") || value.startsWith("//") || value.includes("\\")) {
    return null;
  }
  return value;
}
