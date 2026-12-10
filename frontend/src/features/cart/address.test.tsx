import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import type { components } from "../../shared/api/schema";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

type Address = components["schemas"]["DeliveryAddress"];

const member = { id: "30000000-0000-4000-8000-000000000001", username: "reader.one" };
const otherMember = { id: "30000000-0000-4000-8000-000000000002", username: "reader.two" };
const addressId = "70000000-0000-4000-8000-000000000001";

function address(overrides: Partial<Address> = {}): Address {
  return {
    id: addressId,
    recipientName: "Ravi Reader",
    contactPhone: "+919876543210",
    addressLine1: "12 Paper Lane",
    locality: "Pune",
    region: "Maharashtra",
    postalCode: "411001",
    countryCode: "IN",
    label: "Home",
    isDefault: true,
    createdAt: "2026-12-01T10:00:00Z",
    updatedAt: "2026-12-01T10:00:00Z",
    ...overrides,
  };
}

describe("member delivery addresses", () => {
  it("creates, edits, makes default, and deletes only server-returned addresses", async () => {
    let addresses: Address[] = [];
    server.use(
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json(addresses)),
      http.post("*/api/v1/members/me/addresses", async ({ request }) => {
        const body = await request.json() as Omit<Address, "id" | "isDefault" | "createdAt" | "updatedAt">;
        const created = address({
          ...body,
          id: addresses.length === 0 ? addressId : "70000000-0000-4000-8000-000000000002",
          isDefault: false,
        });
        addresses = [...addresses, created];
        return HttpResponse.json(created, { status: 201 });
      }),
      http.patch("*/api/v1/members/me/addresses/:addressId", async ({ request }) => {
        const body = await request.json() as Partial<Address>;
        addresses = addresses.map((current) => current.id === addressId
          ? { ...current, ...body, updatedAt: "2026-12-02T10:00:00Z" }
          : current);
        return HttpResponse.json(addresses.find((current) => current.id === addressId));
      }),
      http.put("*/api/v1/members/me/addresses/:selectedAddressId/default", ({ params }) => {
        addresses = addresses.map((current) => ({ ...current, isDefault: current.id === params.selectedAddressId }));
        return HttpResponse.json(addresses.find((current) => current.id === params.selectedAddressId));
      }),
      http.delete("*/api/v1/members/me/addresses/:deletedAddressId", ({ params }) => {
        addresses = addresses.filter((current) => current.id !== params.deletedAddressId);
        return new HttpResponse(null, { status: 204 });
      }),
    );

    renderApp("/addresses", member);

    expect(await screen.findByRole("heading", { name: "Your delivery addresses" })).toBeVisible();
    fireEvent.click(screen.getByRole("button", { name: "Add address" }));
    fireEvent.change(screen.getByLabelText("Address label"), { target: { value: "Home" } });
    fireEvent.change(screen.getByLabelText("Recipient name"), { target: { value: "Ravi Reader" } });
    fireEvent.change(screen.getByLabelText("Phone number"), { target: { value: "+919876543210" } });
    fireEvent.change(screen.getByLabelText("Address line 1"), { target: { value: "12 Paper Lane" } });
    fireEvent.change(screen.getByLabelText("City / locality"), { target: { value: "Pune" } });
    fireEvent.change(screen.getByLabelText("State / region"), { target: { value: "Maharashtra" } });
    fireEvent.change(screen.getByLabelText("Postal code"), { target: { value: "411001" } });
    fireEvent.change(screen.getByLabelText("Country code"), { target: { value: "IN" } });
    expect(screen.getByLabelText("Recipient name")).toHaveAttribute("autocomplete", "name");
    fireEvent.click(screen.getByRole("button", { name: "Save address" }));

    const savedAddress = await screen.findByRole("article", { name: "Home address" });

    fireEvent.click(screen.getByRole("button", { name: "Add address" }));
    fireEvent.change(screen.getByLabelText("Address label"), { target: { value: "Office" } });
    fireEvent.change(screen.getByLabelText("Recipient name"), { target: { value: "Ravi Reader" } });
    fireEvent.change(screen.getByLabelText("Phone number"), { target: { value: "+919876543210" } });
    fireEvent.change(screen.getByLabelText("Address line 1"), { target: { value: "21 Book Street" } });
    fireEvent.change(screen.getByLabelText("City / locality"), { target: { value: "Pune" } });
    fireEvent.change(screen.getByLabelText("State / region"), { target: { value: "Maharashtra" } });
    fireEvent.change(screen.getByLabelText("Postal code"), { target: { value: "411001" } });
    fireEvent.change(screen.getByLabelText("Country code"), { target: { value: "IN" } });
    fireEvent.click(screen.getByRole("button", { name: "Save address" }));
    const officeAddress = await screen.findByRole("article", { name: "Office address" });
    fireEvent.click(within(officeAddress).getByRole("button", { name: "Make default" }));
    expect(await within(officeAddress).findByText("Default address")).toBeVisible();

    fireEvent.click(within(savedAddress).getByRole("button", { name: "Edit Home" }));
    fireEvent.change(screen.getByLabelText("Address line 1"), { target: { value: "14 Paper Lane" } });
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() => expect(within(savedAddress).getByText("14 Paper Lane")).toBeVisible());

    fireEvent.click(within(savedAddress).getByRole("button", { name: "Delete Home" }));
    expect(await screen.findByRole("article", { name: "Office address" })).toBeVisible();
    fireEvent.click(within(officeAddress).getByRole("button", { name: "Delete Office" }));
    expect(await screen.findByText("You have no saved delivery addresses.")).toBeVisible();
  });

  it("keeps server field validation attached to its input", async () => {
    server.use(
      http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([])),
      http.post("*/api/v1/members/me/addresses", () =>
        HttpResponse.json(
          {
            type: "about:blank",
            title: "Validation Failed",
            status: 400,
            code: "VALIDATION_FAILED",
            correlationId: "address-test",
            errors: [{ field: "postalCode", reason: "must be a valid postal code" }],
          },
          { status: 400 },
        ),
      ),
    );

    renderApp("/addresses", member);

    fireEvent.click(await screen.findByRole("button", { name: "Add address" }));
    fireEvent.change(screen.getByLabelText("Recipient name"), { target: { value: "Ravi Reader" } });
    fireEvent.change(screen.getByLabelText("Phone number"), { target: { value: "+919876543210" } });
    fireEvent.change(screen.getByLabelText("Address line 1"), { target: { value: "12 Paper Lane" } });
    fireEvent.change(screen.getByLabelText("City / locality"), { target: { value: "Pune" } });
    fireEvent.change(screen.getByLabelText("State / region"), { target: { value: "Maharashtra" } });
    fireEvent.change(screen.getByLabelText("Postal code"), { target: { value: "invalid" } });
    fireEvent.click(screen.getByRole("button", { name: "Save address" }));

    expect(await screen.findByText("must be a valid postal code")).toBeVisible();
    expect(screen.getByLabelText("Postal code")).toHaveAttribute("aria-invalid", "true");
  });

  it("clears transient address form values when the signed-in member changes", async () => {
    server.use(http.get("*/api/v1/members/me/addresses", () => HttpResponse.json([])));
    const { queryClient } = renderApp("/addresses", member);

    fireEvent.click(await screen.findByRole("button", { name: "Add address" }));
    fireEvent.change(screen.getByLabelText("Recipient name"), { target: { value: "Ravi Reader" } });

    server.use(http.get("*/api/v1/members/me", () => HttpResponse.json(otherMember)));
    await queryClient.invalidateQueries({ queryKey: ["session"] });

    expect(await screen.findByRole("button", { name: "Add address" })).toBeVisible();
    expect(screen.queryByLabelText("Recipient name")).not.toBeInTheDocument();
  });
});
