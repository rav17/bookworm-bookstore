import { useState } from "react";
import { Link } from "react-router";
import { useSession } from "../../app/sessionContext";
import { describeError } from "../../shared/api/errors";
import { EmptyState, ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { AddressForm } from "./AddressForm";
import {
  useCreateMemberAddress,
  useDeleteMemberAddress,
  useMemberAddresses,
  useSetDefaultMemberAddress,
  useUpdateMemberAddress,
  type DeliveryAddress,
  type DeliveryAddressInput,
} from "./addressApi";

export function AddressBook() {
  const session = useSession();
  if (session.status === "guest") {
    return (
      <section aria-labelledby="address-book-heading">
        <h1 id="address-book-heading">Your delivery addresses</h1>
        <p>Sign in to manage saved delivery addresses. <Link to="/sign-in" state={{ returnTo: "/addresses" }}>Sign in</Link></p>
      </section>
    );
  }
  if (session.status !== "member") {
    return <LoadingState label="Checking your session…" />;
  }
  return <MemberAddressBook key={session.member.id} />;
}

function MemberAddressBook() {
  const addressesQuery = useMemberAddresses();
  const createAddress = useCreateMemberAddress();
  const updateAddress = useUpdateMemberAddress();
  const deleteAddress = useDeleteMemberAddress();
  const setDefaultAddress = useSetDefaultMemberAddress();
  const [editingAddress, setEditingAddress] = useState<DeliveryAddress>();
  const [creating, setCreating] = useState(false);
  const [actionError, setActionError] = useState<string>();

  if (addressesQuery.isPending) {
    return <LoadingState label="Loading your saved addresses…" />;
  }
  if (addressesQuery.isError) {
    return <ErrorState error={addressesQuery.error} onRetry={() => void addressesQuery.refetch()} />;
  }

  async function saveAddress(input: DeliveryAddressInput) {
    setActionError(undefined);
    if (editingAddress) {
      await updateAddress.mutateAsync({ addressId: editingAddress.id, body: input });
      setEditingAddress(undefined);
    } else {
      await createAddress.mutateAsync(input);
      setCreating(false);
    }
  }

  const busy = createAddress.isPending || updateAddress.isPending || deleteAddress.isPending || setDefaultAddress.isPending;

  return (
    <section className="address-book" aria-labelledby="address-book-heading">
      <h1 id="address-book-heading">Your delivery addresses</h1>
      {actionError ? <p className="state state--error" role="alert">{actionError}</p> : null}
      {addressesQuery.data.length === 0 && !creating ? (
        <EmptyState title="You have no saved delivery addresses.">
          <button className="button" type="button" onClick={() => setCreating(true)}>Add address</button>
        </EmptyState>
      ) : (
        <>
          {addressesQuery.data.length > 0 ? (
            <div className="address-list" aria-label="Saved delivery addresses">
              {addressesQuery.data.map((address) => {
                const label = address.label || address.recipientName;
                return (
                  <article className="address-card" key={address.id} aria-label={`${label} address`}>
                    <h2>{label}</h2>
                    {address.isDefault ? <p role="status">Default address</p> : null}
                    <p>{address.recipientName}</p>
                    <p>{address.contactPhone}</p>
                    <p>{address.addressLine1}{address.addressLine2 ? `, ${address.addressLine2}` : ""}</p>
                    <p>{address.locality}, {address.region} {address.postalCode}, {address.countryCode}</p>
                    {editingAddress?.id === address.id ? (
                      <AddressForm
                        address={address}
                        onSave={saveAddress}
                        onCancel={() => setEditingAddress(undefined)}
                      />
                    ) : (
                      <div className="address-card__actions">
                        <button
                          className="button button--secondary"
                          type="button"
                          disabled={busy}
                          onClick={() => {
                            setActionError(undefined);
                            setEditingAddress(address);
                          }}
                        >
                          Edit {label}
                        </button>
                        {!address.isDefault ? (
                          <button
                            className="button button--secondary"
                            type="button"
                            disabled={busy}
                            onClick={() => {
                              setActionError(undefined);
                              setDefaultAddress.mutate(address.id, {
                                onError: (cause) => setActionError(describeError(cause).message),
                              });
                            }}
                          >
                            Make default
                          </button>
                        ) : null}
                        <button
                          className="button button--secondary"
                          type="button"
                          disabled={busy}
                          onClick={() => {
                            setActionError(undefined);
                            deleteAddress.mutate(address.id, {
                              onError: (cause) => setActionError(describeError(cause).message),
                            });
                          }}
                        >
                          Delete {label}
                        </button>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          ) : null}
          {creating ? (
            <section aria-labelledby="new-address-heading">
              <h2 id="new-address-heading">Add a delivery address</h2>
              <AddressForm onSave={saveAddress} onCancel={() => setCreating(false)} />
            </section>
          ) : (
            <button className="button" type="button" disabled={busy} onClick={() => setCreating(true)}>
              Add address
            </button>
          )}
        </>
      )}
    </section>
  );
}
