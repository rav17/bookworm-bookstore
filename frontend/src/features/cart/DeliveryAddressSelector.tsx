import type { DeliveryAddress } from "./addressApi";

interface DeliveryAddressSelectorProps {
  addresses: DeliveryAddress[];
  selectedAddressId: string;
  onSelect: (addressId: string) => void;
}

export function DeliveryAddressSelector({
  addresses,
  selectedAddressId,
  onSelect,
}: DeliveryAddressSelectorProps) {
  return (
    <div className="form-field">
      <label htmlFor="checkout-address">Delivery address</label>
      <select
        id="checkout-address"
        value={selectedAddressId}
        onChange={(event) => onSelect(event.currentTarget.value)}
      >
        <option value="">Select a saved address</option>
        {addresses.map((address) => (
          <option key={address.id} value={address.id}>
            {address.label || address.recipientName} — {address.addressLine1}, {address.locality}
            {address.isDefault ? " (default)" : ""}
          </option>
        ))}
      </select>
    </div>
  );
}
