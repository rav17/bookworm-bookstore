import { useQuery } from "@tanstack/react-query";
import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { components } from "../../shared/api/schema";
import { toSearchQuery, type CatalogSearch } from "./catalogSearch";

export type BookSummary = components["schemas"]["BookSummary"];
export type BookPage = components["schemas"]["BookPage"];
export type HomeSection = components["schemas"]["HomeSection"];
export type Category = components["schemas"]["Category"];
export type Publisher = components["schemas"]["Publisher"];
export type RecommendationList = components["schemas"]["RecommendationList"];

// Catalogue visibility depends on the caller (entitlement-only books), so every catalogue
// query is cleared with other private queries when the signed-in identity changes.
const identityScoped = { private: true };
const referenceStaleTime = 5 * 60_000;

export const catalogKeys = {
  all: ["catalog"] as const,
  home: () => [...catalogKeys.all, "home"] as const,
  search: (search: CatalogSearch) => [...catalogKeys.all, "search", search] as const,
  related: (bookId: string) => [...catalogKeys.all, "related", bookId] as const,
  categories: () => [...catalogKeys.all, "categories"] as const,
  publishers: () => [...catalogKeys.all, "publishers"] as const,
};

export const recommendationKeys = {
  member: (memberId: string) => ["member", memberId, "recommendations"] as const,
};

export function useMemberRecommendations(memberId: string) {
  return useQuery({
    queryKey: recommendationKeys.member(memberId),
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/members/me/recommendations", { signal })),
    meta: identityScoped,
  });
}

export function useCatalogHome() {
  return useQuery({
    queryKey: catalogKeys.home(),
    queryFn: async ({ signal }) => requireApiData(await api.GET("/api/v1/home", { signal })),
    meta: identityScoped,
  });
}

export function useBookSearch(search: CatalogSearch) {
  return useQuery({
    queryKey: catalogKeys.search(search),
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/books", { params: { query: toSearchQuery(search) }, signal })),
    meta: identityScoped,
  });
}

export function useRelatedBooks(bookId: string) {
  return useQuery({
    queryKey: catalogKeys.related(bookId),
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/books/{bookId}/related", { params: { path: { bookId } }, signal })),
    meta: identityScoped,
  });
}

export function useCategories() {
  return useQuery({
    queryKey: catalogKeys.categories(),
    queryFn: async ({ signal }) => requireApiData(await api.GET("/api/v1/categories", { signal })),
    select: sortCategories,
    staleTime: referenceStaleTime,
    meta: identityScoped,
  });
}

export function usePublishers() {
  return useQuery({
    queryKey: catalogKeys.publishers(),
    queryFn: async ({ signal }) => requireApiData(await api.GET("/api/v1/publishers", { signal })),
    select: sortPublishers,
    staleTime: referenceStaleTime,
    meta: identityScoped,
  });
}

function sortCategories(categories: Category[]): Category[] {
  return [...categories].sort((a, b) => a.displayOrder - b.displayOrder || a.name.localeCompare(b.name));
}

function sortPublishers(publishers: Publisher[]): Publisher[] {
  return [...publishers].sort((a, b) => a.name.localeCompare(b.name));
}
