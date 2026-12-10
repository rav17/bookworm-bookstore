import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import { cartKeys, checkoutQuoteKey, type Cart } from "./cartApi";

export function useSetCartCoupon() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (code: string) =>
      requireApiData(await api.PUT("/api/v1/cart/coupon", { body: { code } })),
    onSuccess: async (cart) => {
      queryClient.setQueryData<Cart>(cartKeys.cart, cart);
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}

export function useClearCartCoupon() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => requireApiData(await api.DELETE("/api/v1/cart/coupon")),
    onSuccess: async (cart) => {
      queryClient.setQueryData<Cart>(cartKeys.cart, cart);
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}

export function useSetCartPoints() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (points: number) =>
      requireApiData(await api.PUT("/api/v1/cart/points", { body: { points } })),
    onSuccess: async (cart) => {
      queryClient.setQueryData<Cart>(cartKeys.cart, cart);
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}

export function useClearCartPoints() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => requireApiData(await api.DELETE("/api/v1/cart/points")),
    onSuccess: async (cart) => {
      queryClient.setQueryData<Cart>(cartKeys.cart, cart);
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: cartKeys.cart });
    },
  });
}
