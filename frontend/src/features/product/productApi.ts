import { useQuery } from "@tanstack/react-query";
import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { components } from "../../shared/api/schema";
import { isUuid } from "../../shared/lib/format";

export type BookDetail = components["schemas"]["BookDetail"];
export type BookFormat = components["schemas"]["BookFormat"];

export const productKeys = {
  detail: (bookId: string) => ["catalog", "book", bookId] as const,
};

export function useBookDetail(bookId: string) {
  return useQuery({
    queryKey: productKeys.detail(bookId),
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/books/{bookId}", { params: { path: { bookId } }, signal })),
    enabled: isUuid(bookId),
    // Revalidate on every visit so a book that lost visibility is concealed rather than served from cache.
    staleTime: 0,
    meta: { private: true },
  });
}
