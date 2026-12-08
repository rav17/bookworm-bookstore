import type { operations } from "../../shared/api/schema";
import { isUuid } from "../../shared/lib/format";

type SearchQuery = NonNullable<operations["searchBooks"]["parameters"]["query"]>;
export type SortOption = NonNullable<SearchQuery["sort"]>;

export const sortOptions: readonly { value: SortOption; label: string }[] = [
  { value: "title,asc", label: "Title (A to Z)" },
  { value: "price,asc", label: "Price (low to high)" },
  { value: "price,desc", label: "Price (high to low)" },
];

export const defaultSort: SortOption = "title,asc";
export const searchPageSize = 20;
export const maxQueryLength = 100;

/** The catalogue has no language listing endpoint; the initial customer language is English (spec assumption). */
export const knownLanguageCodes: readonly string[] = ["en"];

export interface CatalogFilters {
  q?: string;
  categoryId?: string;
  publisherId?: string;
  language?: string;
  format?: string;
  minPrice?: number;
  maxPrice?: number;
  sort: SortOption;
}

export interface CatalogSearch extends CatalogFilters {
  page: number;
}

export interface ParsedCatalogSearch {
  search: CatalogSearch;
  /** True when the URL contained unsupported keys or invalid values that were dropped. */
  ignored: boolean;
}

const supportedKeys = new Set([
  "q",
  "categoryId",
  "publisherId",
  "language",
  "format",
  "minPrice",
  "maxPrice",
  "sort",
  "page",
]);
const languagePattern = /^[A-Za-z]{2,3}(-[A-Za-z0-9]{1,4})?$/;
const formatPattern = /^[A-Za-z0-9_]{1,32}$/;
const pricePattern = /^\d{1,9}(\.\d{1,2})?$/;
const pagePattern = /^\d{1,6}$/;

function parseQuery(value: string): string | undefined {
  const trimmed = value.trim();
  return trimmed.length > 0 && trimmed.length <= maxQueryLength ? trimmed : undefined;
}

export function parsePrice(value: string): number | undefined {
  const trimmed = value.trim();
  return pricePattern.test(trimmed) ? Number(trimmed) : undefined;
}

function parseSort(value: string): SortOption | undefined {
  return sortOptions.find((option) => option.value === value)?.value;
}

export function parseCatalogSearch(params: URLSearchParams): ParsedCatalogSearch {
  let ignored = false;
  for (const key of params.keys()) {
    if (!supportedKeys.has(key)) {
      ignored = true;
    }
  }

  function read<T>(key: string, parse: (value: string) => T | undefined): T | undefined {
    const values = params.getAll(key);
    if (values.length > 1) {
      ignored = true;
    }
    const raw = values[0];
    if (raw === undefined || raw === "") {
      return undefined;
    }
    const parsed = parse(raw);
    if (parsed === undefined) {
      ignored = true;
    }
    return parsed;
  }

  const search: CatalogSearch = {
    sort: read("sort", parseSort) ?? defaultSort,
    page: read("page", (value) => (pagePattern.test(value) ? Number(value) : undefined)) ?? 0,
  };
  const q = read("q", parseQuery);
  const categoryId = read("categoryId", (value) => (isUuid(value) ? value : undefined));
  const publisherId = read("publisherId", (value) => (isUuid(value) ? value : undefined));
  const language = read("language", (value) => (languagePattern.test(value) ? value : undefined));
  const format = read("format", (value) => (formatPattern.test(value) ? value : undefined));
  let minPrice = read("minPrice", parsePrice);
  let maxPrice = read("maxPrice", parsePrice);
  if (minPrice !== undefined && maxPrice !== undefined && minPrice > maxPrice) {
    ignored = true;
    minPrice = undefined;
    maxPrice = undefined;
  }

  if (q !== undefined) search.q = q;
  if (categoryId !== undefined) search.categoryId = categoryId;
  if (publisherId !== undefined) search.publisherId = publisherId;
  if (language !== undefined) search.language = language;
  if (format !== undefined) search.format = format;
  if (minPrice !== undefined) search.minPrice = minPrice;
  if (maxPrice !== undefined) search.maxPrice = maxPrice;
  return { search, ignored };
}

/** Serialises only supported, non-default search state in a stable order. */
export function toCatalogSearchParams(search: CatalogSearch): URLSearchParams {
  const params = new URLSearchParams();
  if (search.q) params.set("q", search.q);
  if (search.categoryId) params.set("categoryId", search.categoryId);
  if (search.publisherId) params.set("publisherId", search.publisherId);
  if (search.language) params.set("language", search.language);
  if (search.format) params.set("format", search.format);
  if (search.minPrice !== undefined) params.set("minPrice", String(search.minPrice));
  if (search.maxPrice !== undefined) params.set("maxPrice", String(search.maxPrice));
  if (search.sort !== defaultSort) params.set("sort", search.sort);
  if (search.page > 0) params.set("page", String(search.page));
  return params;
}

export function catalogSearchHref(search: CatalogSearch): string {
  const query = toCatalogSearchParams(search).toString();
  return query ? `/books?${query}` : "/books";
}

export function toSearchQuery(search: CatalogSearch): SearchQuery {
  const { page, sort, ...filters } = search;
  return { ...filters, page, size: searchPageSize, sort };
}

export interface FilterFormValues {
  q: string;
  categoryId: string;
  publisherId: string;
  language: string;
  format: string;
  minPrice: string;
  maxPrice: string;
  sort: SortOption;
}

export type FilterFormErrors = Partial<Record<"q" | "minPrice" | "maxPrice", string>>;

export function toFilterFormValues(search: CatalogSearch): FilterFormValues {
  return {
    q: search.q ?? "",
    categoryId: search.categoryId ?? "",
    publisherId: search.publisherId ?? "",
    language: search.language ?? "",
    format: search.format ?? "",
    minPrice: search.minPrice === undefined ? "" : String(search.minPrice),
    maxPrice: search.maxPrice === undefined ? "" : String(search.maxPrice),
    sort: search.sort,
  };
}

export function validateFilterForm(
  values: FilterFormValues,
): { ok: true; filters: CatalogFilters } | { ok: false; errors: FilterFormErrors } {
  const errors: FilterFormErrors = {};
  const q = values.q.trim();
  if (q.length > maxQueryLength) {
    errors.q = `Search text must be ${maxQueryLength} characters or fewer.`;
  }
  const priceError = "Enter a price such as 199 or 199.50, without a currency symbol.";
  const minPrice = values.minPrice.trim() === "" ? undefined : parsePrice(values.minPrice);
  const maxPrice = values.maxPrice.trim() === "" ? undefined : parsePrice(values.maxPrice);
  if (values.minPrice.trim() !== "" && minPrice === undefined) {
    errors.minPrice = priceError;
  }
  if (values.maxPrice.trim() !== "" && maxPrice === undefined) {
    errors.maxPrice = priceError;
  } else if (minPrice !== undefined && maxPrice !== undefined && minPrice > maxPrice) {
    errors.maxPrice = "Maximum price must be at least the minimum price.";
  }
  if (Object.keys(errors).length > 0) {
    return { ok: false, errors };
  }

  const filters: CatalogFilters = { sort: values.sort };
  if (q) filters.q = q;
  if (values.categoryId) filters.categoryId = values.categoryId;
  if (values.publisherId) filters.publisherId = values.publisherId;
  if (values.language) filters.language = values.language;
  if (values.format) filters.format = values.format;
  if (minPrice !== undefined) filters.minPrice = minPrice;
  if (maxPrice !== undefined) filters.maxPrice = maxPrice;
  return { ok: true, filters };
}
