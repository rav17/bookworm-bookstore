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

export const checkoutQuoteKey = ["checkout", "quote"] as const;

export function useCart(enabled = true) {
  return useQuery({
    queryKey: cartKeys.cart,
    queryFn: async ({ signal }) => requireApiData(await api.GET("/api/v1/cart", { signal })),
    enabled,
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
    onSuccess: async (cart) => {
      queryClient.setQueryData(cartKeys.cart, cart);
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
    onError: () => {
      // A rejected write may coincide with basket changes elsewhere; re-read the server's basket.
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}

export function useRemoveCartItem() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (bookFormatId: string) =>
      requireApiData(
        await api.DELETE("/api/v1/cart/items/{bookFormatId}", {
          params: { path: { bookFormatId } },
        }),
      ),
    onSuccess: async (cart) => {
      queryClient.setQueryData(cartKeys.cart, cart);
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}
