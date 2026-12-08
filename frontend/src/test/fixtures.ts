import type { components } from "../shared/api/schema";

type Schemas = components["schemas"];

export const ids = {
  lanternBook: "40000000-0000-4000-8000-000000000001",
  orbitBook: "40000000-0000-4000-8000-000000000002",
  restrictedBook: "40000000-0000-4000-8000-000000000099",
  lanternEbook: "60000000-0000-4000-8000-000000000001",
  lanternPaperback: "60000000-0000-4000-8000-000000000002",
  orbitHardcover: "60000000-0000-4000-8000-000000000004",
  fictionCategory: "10000000-0000-4000-8000-000000000001",
  scienceCategory: "10000000-0000-4000-8000-000000000002",
  harbourPublisher: "20000000-0000-4000-8000-000000000001",
} as const;

export function inr(amount: number): Schemas["Price"] {
  return { amount, currency: "INR" };
}

export function bookSummary(overrides: Partial<Schemas["BookSummary"]> = {}): Schemas["BookSummary"] {
  return {
    id: ids.lanternBook,
    title: "The Lantern Archive",
    authors: ["Mira Sen"],
    publisherName: "Harbour Lane Press",
    startingPrice: inr(199),
    available: true,
    ...overrides,
  };
}

export function bookPage(
  items: Schemas["BookSummary"][],
  overrides: Partial<Schemas["BookPage"]> = {},
): Schemas["BookPage"] {
  return {
    items,
    page: 0,
    size: 20,
    totalItems: items.length,
    totalPages: items.length > 0 ? 1 : 0,
    hasNext: false,
    ...overrides,
  };
}

export function bookDetail(overrides: Partial<Schemas["BookDetail"]> = {}): Schemas["BookDetail"] {
  return {
    id: ids.lanternBook,
    title: "The Lantern Archive",
    description: "An archivist follows a trail of letters through a changing coastal town.",
    authors: [{ name: "Mira Sen", biography: "Mira Sen writes about coastal archives." }],
    formats: [
      { id: ids.lanternEbook, format: "EBOOK", price: inr(199) },
      { id: ids.lanternPaperback, format: "PAPERBACK", price: inr(499) },
    ],
    genres: ["Literary Fiction"],
    language: "en",
    publisher: { id: ids.harbourPublisher, name: "Harbour Lane Press" },
    rating: 4.6,
    copiesSold: 920,
    tentativeDeliveryDate: "2026-12-10",
    available: true,
    ...overrides,
  };
}

export function cartLine(overrides: Partial<Schemas["CartLine"]> = {}): Schemas["CartLine"] {
  return {
    bookId: ids.lanternBook,
    bookFormatId: ids.lanternPaperback,
    formatCode: "PAPERBACK",
    quantity: 1,
    unitPrice: inr(499),
    lineTotal: inr(499),
    physical: true,
    available: true,
    ...overrides,
  };
}

export function cart(items: Schemas["CartLine"][] = []): Schemas["Cart"] {
  const subtotal = items.reduce((sum, line) => sum + line.lineTotal.amount, 0);
  return {
    items,
    itemCount: items.reduce((sum, line) => sum + line.quantity, 0),
    totals: {
      subtotal: inr(subtotal),
      tax: inr(0),
      delivery: inr(0),
      couponDiscount: inr(0),
      pointsValue: inr(0),
      payable: inr(subtotal),
    },
  };
}

export function problem(
  status: number,
  code: Schemas["ErrorCode"],
  title: string,
  detail?: string,
): Schemas["Problem"] {
  return {
    type: "about:blank",
    title,
    status,
    code,
    correlationId: `test-${status}`,
    ...(detail ? { detail } : {}),
  };
}
