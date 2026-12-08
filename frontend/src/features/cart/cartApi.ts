import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { components } from "../../shared/api/schema";

export type Cart = components["schemas"]["Cart"];
export type CartLine = components["schemas"]["CartLine"];

export interface SetCartItemQuantityInput {
  /** Server-supplied catalogue format UUID. */
  bookFormatId: string;
  /** Desired final quantity for the format, not an increment. */
  quantity: number;
}

export const cartKeys = {
  cart: ["cart"] as const,
};

export function useCart() {
  return useQuery({
    queryKey: cartKeys.cart,
    queryFn: async ({ signal }) => requireApiData(await api.GET("/api/v1/cart", { signal })),
    meta: { private: true },
  });
}

export function useSetCartItemQuantity() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ bookFormatId, quantity }: SetCartItemQuantityInput) =>
      requireApiData(
        await api.PUT("/api/v1/cart/items/{bookFormatId}", {
          params: { path: { bookFormatId } },
          body: { quantity },
        }),
      ),
    onSuccess: (cart) => {
      queryClient.setQueryData(cartKeys.cart, cart);
    },
    onError: () => {
      // A rejected write may coincide with basket changes elsewhere; re-read the server's basket.
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}
