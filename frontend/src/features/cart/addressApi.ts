import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "../../shared/api/client";
import { requireApiData } from "../../shared/api/errors";
import type { components } from "../../shared/api/schema";
import { checkoutQuoteKey } from "./cartApi";

export type DeliveryAddress = components["schemas"]["DeliveryAddress"];
export type DeliveryAddressInput = components["schemas"]["DeliveryAddressInput"];
export type DeliveryAddressPatch = components["schemas"]["DeliveryAddressPatch"];

export const addressKeys = {
  list: ["member", "addresses"] as const,
};

export function useMemberAddresses(enabled = true) {
  return useQuery({
    queryKey: addressKeys.list,
    queryFn: async ({ signal }) =>
      requireApiData(await api.GET("/api/v1/members/me/addresses", { signal })),
    enabled,
    meta: { private: true },
  });
}

function useAddressMutation<TInput>(mutationFn: (input: TInput) => Promise<unknown>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: addressKeys.list });
      await queryClient.invalidateQueries({ queryKey: checkoutQuoteKey });
    },
  });
}

export function useCreateMemberAddress() {
  return useAddressMutation(async (body: DeliveryAddressInput) =>
    requireApiData(await api.POST("/api/v1/members/me/addresses", { body })),
  );
}

export function useUpdateMemberAddress() {
  return useAddressMutation(async ({ addressId, body }: { addressId: string; body: DeliveryAddressPatch }) =>
    requireApiData(
      await api.PATCH("/api/v1/members/me/addresses/{addressId}", {
        params: { path: { addressId } },
        body,
      }),
    ),
  );
}

export function useDeleteMemberAddress() {
  return useAddressMutation(async (addressId: string) => {
    const result = await api.DELETE("/api/v1/members/me/addresses/{addressId}", {
      params: { path: { addressId } },
    });
    if (!result.response.ok) {
      requireApiData(result);
    }
  });
}

export function useSetDefaultMemberAddress() {
  return useAddressMutation(async (addressId: string) =>
    requireApiData(
      await api.PUT("/api/v1/members/me/addresses/{addressId}/default", {
        params: { path: { addressId } },
      }),
    ),
  );
}
