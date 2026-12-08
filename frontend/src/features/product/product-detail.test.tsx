import { act, screen, waitFor, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it } from "vitest";
import { bookDetail, bookSummary, cart, cartLine, ids, inr, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

const detailPath = `/books/${ids.lanternBook}`;

function definition(term: string): string {
  const termElement = screen.getByText(term, { selector: "dt" });
  return termElement.nextElementSibling?.textContent ?? "";
}

function serveBook(detail = bookDetail(), related = [bookSummary({ id: ids.orbitBook, title: "Orbit of Quiet Stars" })]) {
  server.use(
    http.get("*/api/v1/books/:bookId", () => HttpResponse.json(detail)),
    http.get("*/api/v1/books/:bookId/related", () => HttpResponse.json(related)),
  );
}

function serveCart(current = cart()) {
  server.use(http.get("*/api/v1/cart", () => HttpResponse.json(current)));
}

function recordCartWrites(respond: (bookFormatId: string, quantity: number) => Response) {
  const writes: { bookFormatId: string; quantity: number; csrf: string | null }[] = [];
  server.use(
    http.put("*/api/v1/cart/items/:bookFormatId", async ({ params, request }) => {
      const body = (await request.json()) as { quantity: number };
      const bookFormatId = String(params.bookFormatId);
      writes.push({ bookFormatId, quantity: body.quantity, csrf: request.headers.get("X-XSRF-TOKEN") });
      return respond(bookFormatId, body.quantity);
    }),
  );
  return writes;
}

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=test-csrf-token; Path=/";
});

describe("product details", () => {
  it("labels curated rating, sales and delivery estimate, and marks a missing biography", async () => {
    serveBook(
      bookDetail({
        authors: [
          { name: "Mira Sen", biography: "Mira Sen writes about coastal archives." },
          { name: "Arjun Vale" },
        ],
      }),
    );
    serveCart();
    renderApp(detailPath);

    expect(await screen.findByRole("heading", { level: 1, name: "The Lantern Archive" })).toBeInTheDocument();
    expect(definition("Curated rating")).toBe("4.6 out of 5 (Book Worm curated rating, not a member review average)");
    expect(definition("Copies sold")).toBe("920");
    expect(definition("Estimated delivery")).toBe("10 December 2026 (an estimate, not a guarantee)");
    expect(definition("Availability")).toBe("In stock");
    expect(definition("Language")).toBe("English");
    expect(screen.getByText("Mira Sen writes about coastal archives.")).toBeInTheDocument();
    expect(within(screen.getByRole("region", { name: "About the authors" })).getByText("Biography unavailable.")).toBeInTheDocument();
  });

  it("identifies absent optional values as unavailable instead of zero", async () => {
    const { rating, copiesSold, tentativeDeliveryDate, ...withoutOptional } = bookDetail();
    expect([rating, copiesSold, tentativeDeliveryDate]).not.toContain(undefined);
    serveBook(withoutOptional);
    serveCart();
    renderApp(detailPath);

    await screen.findByRole("heading", { level: 1, name: "The Lantern Archive" });
    expect(definition("Curated rating")).toBe("Not available");
    expect(definition("Copies sold")).toBe("Not available");
    expect(definition("Estimated delivery")).toBe("Not available");
  });

  it("shows the same not-found experience for restricted, missing and malformed book links", async () => {
    server.use(
      http.get("*/api/v1/books/:bookId", () =>
        HttpResponse.json(problem(404, "NOT_FOUND", "Not Found", "Book not found."), { status: 404 }),
      ),
      http.get("*/api/v1/books/:bookId/related", () =>
        HttpResponse.json(problem(404, "NOT_FOUND", "Not Found", "Book not found."), { status: 404 }),
      ),
    );

    const pages: string[] = [];
    for (const path of [`/books/${ids.restrictedBook}`, `/books/${ids.orbitBook}`, "/books/not-a-uuid"]) {
      const view = renderApp(path);
      const heading = await screen.findByRole("heading", { level: 1, name: "Book not found" });
      pages.push(heading.closest("section")?.textContent ?? "");
      view.unmount();
    }

    expect(new Set(pages).size).toBe(1);
    expect(pages[0]).toContain("This book does not exist or is not available to you.");
  });

  it("conceals previously displayed details when the book stops being accessible", async () => {
    let accessible = true;
    server.use(
      http.get("*/api/v1/books/:bookId", () =>
        accessible
          ? HttpResponse.json(bookDetail())
          : HttpResponse.json(problem(404, "NOT_FOUND", "Not Found"), { status: 404 }),
      ),
      http.get("*/api/v1/books/:bookId/related", () => HttpResponse.json([])),
    );
    serveCart();
    const { queryClient } = renderApp(detailPath);
    await screen.findByRole("heading", { level: 1, name: "The Lantern Archive" });

    accessible = false;
    await act(() => queryClient.invalidateQueries());

    expect(await screen.findByRole("heading", { level: 1, name: "Book not found" })).toBeInTheDocument();
    expect(screen.queryByText("The Lantern Archive")).not.toBeInTheDocument();
    expect(screen.queryByText(/coastal town/)).not.toBeInTheDocument();
  });

  it("shows related books and opens them", async () => {
    serveBook();
    serveCart();
    const { user, router } = renderApp(detailPath);

    const related = await screen.findByRole("region", { name: "Related books" });
    await user.click(await within(related).findByRole("link", { name: "Orbit of Quiet Stars" }));

    await waitFor(() => expect(router.state.location.pathname).toBe(`/books/${ids.orbitBook}`));
  });

  it("states when no related books are listed", async () => {
    serveBook(bookDetail(), []);
    serveCart();
    renderApp(detailPath);

    const related = await screen.findByRole("region", { name: "Related books" });
    expect(await within(related).findByText("No related books are listed for this title.")).toBeInTheDocument();
  });
});

describe("adding to the basket", () => {
  it("sends the selected server format UUID with a validated whole-number quantity and shows the returned line", async () => {
    serveBook();
    serveCart();
    const writes = recordCartWrites((bookFormatId, quantity) =>
      HttpResponse.json(
        cart([
          cartLine({ bookFormatId, formatCode: "PAPERBACK", quantity, unitPrice: inr(499), lineTotal: inr(998) }),
        ]),
      ),
    );
    const { user } = renderApp(detailPath);

    const submit = await screen.findByRole("button", { name: "Add to basket" });
    await waitFor(() => expect(submit).toBeEnabled());
    await user.click(submit);
    expect(screen.getByRole("group", { name: "Format" })).toHaveAccessibleDescription(/choose a format/i);

    await user.click(screen.getByRole("radio", { name: /paperback/i }));
    const quantity = screen.getByLabelText("Quantity");
    for (const invalid of ["0", "1.5", "-2", "two"]) {
      await user.clear(quantity);
      await user.type(quantity, invalid);
      await user.click(submit);
      expect(quantity).toHaveAttribute("aria-invalid", "true");
      expect(quantity).toHaveAccessibleDescription(/enter a whole number of 1 or more/i);
    }
    expect(writes).toHaveLength(0);

    await user.clear(quantity);
    await user.type(quantity, "2");
    await user.click(submit);

    const status = await screen.findByText(/basket updated/i);
    expect(writes).toEqual([{ bookFormatId: ids.lanternPaperback, quantity: 2, csrf: "test-csrf-token" }]);
    expect(status).toHaveTextContent(
      "Basket updated: Paperback, quantity 2, ₹499.00 each, line total ₹998.00. Your basket now has 2 items.",
    );
    expect(status.closest("[role='status']")).not.toBeNull();
  });

  it("shows the current basket quantity and replaces it rather than adding blindly", async () => {
    serveBook();
    serveCart(cart([cartLine({ quantity: 3, lineTotal: inr(1497) })]));
    const writes = recordCartWrites((bookFormatId, quantity) =>
      HttpResponse.json(cart([cartLine({ bookFormatId, quantity, lineTotal: inr(499 * quantity) })])),
    );
    const { user } = renderApp(detailPath);

    await user.click(await screen.findByRole("radio", { name: /paperback/i }));
    expect(await screen.findByText("Currently in basket: 3. The quantity you enter replaces it.")).toBeInTheDocument();
    await user.clear(screen.getByLabelText("Quantity"));
    await user.type(screen.getByLabelText("Quantity"), "4");
    await user.click(screen.getByRole("button", { name: "Update basket quantity" }));

    expect(await screen.findByText(/basket updated/i)).toHaveTextContent("quantity 4");
    expect(writes).toEqual([{ bookFormatId: ids.lanternPaperback, quantity: 4, csrf: "test-csrf-token" }]);
  });

  it("warns when the server marks the returned line unavailable", async () => {
    serveBook();
    serveCart();
    recordCartWrites((bookFormatId, quantity) =>
      HttpResponse.json(cart([cartLine({ bookFormatId, quantity, available: false })])),
    );
    const { user } = renderApp(detailPath);

    await user.click(await screen.findByRole("radio", { name: /paperback/i }));
    await user.click(screen.getByRole("button", { name: "Add to basket" }));

    expect(await screen.findByText(/not currently available in this quantity/i)).toBeInTheDocument();
  });

  it("reports a stock rejection without claiming success", async () => {
    serveBook();
    serveCart();
    recordCartWrites(() =>
      HttpResponse.json(
        problem(409, "RESOURCE_CONFLICT", "Conflict", "Requested quantity exceeds available stock."),
        { status: 409 },
      ),
    );
    const { user } = renderApp(detailPath);

    await user.click(await screen.findByRole("radio", { name: /paperback/i }));
    await user.click(screen.getByRole("button", { name: "Add to basket" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Requested quantity exceeds available stock.");
    expect(screen.queryByText(/basket updated/i)).not.toBeInTheDocument();
  });

  it("refuses to describe a line the server did not return", async () => {
    serveBook();
    serveCart();
    recordCartWrites(() => HttpResponse.json(cart()));
    const { user } = renderApp(detailPath);

    await user.click(await screen.findByRole("radio", { name: /ebook/i }));
    await user.click(screen.getByRole("button", { name: "Add to basket" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(/did not include the selected format/i);
    expect(screen.queryByText(/basket updated/i)).not.toBeInTheDocument();
  });

  it("preselects the only format", async () => {
    serveBook(bookDetail({ formats: [{ id: ids.orbitHardcover, format: "HARDCOVER", price: inr(699) }] }));
    serveCart();
    renderApp(detailPath);

    expect(await screen.findByRole("radio", { name: /hardcover/i })).toBeChecked();
  });

  it("shows an unavailable book without an add action", async () => {
    serveBook(bookDetail({ available: false }));
    serveCart();
    renderApp(detailPath);

    expect(await screen.findByText("This book is currently unavailable and cannot be added to your basket.")).toBeInTheDocument();
    expect(definition("Availability")).toBe("Currently unavailable");
    expect(screen.queryByRole("button", { name: /basket/i })).not.toBeInTheDocument();
  });

  it("keeps adding disabled with a retry when the basket cannot be read", async () => {
    serveBook();
    server.use(
      http.get("*/api/v1/cart", () =>
        HttpResponse.json(problem(503, "SERVICE_UNAVAILABLE", "Service Unavailable"), { status: 503 }),
      ),
    );
    renderApp(detailPath);

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent(/basket could not be loaded/i);
    expect(within(alert).getByRole("button", { name: "Try again" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Add to basket" })).toBeDisabled();
  });
});
