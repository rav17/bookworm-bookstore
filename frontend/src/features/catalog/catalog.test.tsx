import { screen, waitFor, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { bookDetail, bookPage, bookSummary, cart, ids, problem } from "../../test/fixtures";
import { renderApp } from "../../test/renderApp";
import { server } from "../../test/server";

const categories = [
  { id: ids.scienceCategory, name: "Science Fiction", slug: "science-fiction", displayOrder: 2 },
  { id: ids.fictionCategory, name: "Literary Fiction", slug: "literary-fiction", displayOrder: 1 },
];
const publishers = [{ id: ids.harbourPublisher, name: "Harbour Lane Press" }];

function filterOptionHandlers() {
  return [
    http.get("*/api/v1/categories", () => HttpResponse.json(categories)),
    http.get("*/api/v1/publishers", () => HttpResponse.json(publishers)),
  ];
}

function detailHandlers() {
  return [
    http.get("*/api/v1/books/:bookId", ({ params }) =>
      HttpResponse.json(bookDetail({ id: String(params.bookId), title: "Orbit of Quiet Stars" })),
    ),
    http.get("*/api/v1/books/:bookId/related", () => HttpResponse.json([])),
    http.get("*/api/v1/cart", () => HttpResponse.json(cart())),
  ];
}

function recordSearches(respond: (query: URLSearchParams) => ReturnType<typeof bookPage>) {
  const searches: URLSearchParams[] = [];
  server.use(
    http.get("*/api/v1/books", ({ request }) => {
      const query = new URL(request.url).searchParams;
      searches.push(query);
      return HttpResponse.json(respond(query));
    }),
  );
  return searches;
}

describe("catalogue home", () => {
  it("shows curated sections without presenting recommendations as personal and opens a book", async () => {
    server.use(
      http.get("*/api/v1/home", () =>
        HttpResponse.json({
          sections: [
            { key: "RECOMMENDED", title: "Recommended for You", items: [bookSummary()] },
            {
              key: "BESTSELLERS",
              title: "Bestsellers",
              items: [bookSummary({ id: ids.orbitBook, title: "Orbit of Quiet Stars" })],
            },
          ],
        }),
      ),
      ...detailHandlers(),
    );
    const { user, router } = renderApp("/");

    const recommended = await screen.findByRole("region", { name: "Recommended for You" });
    expect(within(recommended).getByText(/curated by book worm/i)).toBeInTheDocument();
    expect(within(recommended).getByText(/not based on your order history/i)).toBeInTheDocument();
    expect(screen.getByRole("region", { name: "Bestsellers" })).toBeInTheDocument();

    await user.click(within(screen.getByRole("region", { name: "Bestsellers" })).getByRole("link", {
      name: "Orbit of Quiet Stars",
    }));

    expect(await screen.findByRole("heading", { level: 1, name: "Orbit of Quiet Stars" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/books/${ids.orbitBook}`);
  });

  it("states explicitly when there are no curated sections", async () => {
    server.use(http.get("*/api/v1/home", () => HttpResponse.json({ sections: [] })));
    renderApp("/");

    expect(await screen.findByRole("heading", { name: /no featured books/i })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /browse all books/i })).toHaveAttribute("href", "/books");
  });
});

describe("catalogue search", () => {
  it("encodes filters, sort and paging in the URL and restores them when returning from a book", async () => {
    const searches = recordSearches((query) =>
      query.get("page") === "1"
        ? bookPage([bookSummary({ id: ids.orbitBook, title: "Orbit of Quiet Stars" })], {
            page: 1,
            totalItems: 2,
            totalPages: 2,
            hasNext: false,
          })
        : bookPage([bookSummary()], { totalItems: 2, totalPages: 2, hasNext: true }),
    );
    server.use(...filterOptionHandlers(), ...detailHandlers());
    const { user, router } = renderApp("/books");

    expect(await screen.findByText("2 books found")).toBeInTheDocument();
    await user.type(screen.getByLabelText("Search books"), "lantern");
    await screen.findByRole("option", { name: "Literary Fiction" });
    await user.selectOptions(screen.getByLabelText("Category"), "Literary Fiction");
    await screen.findByRole("option", { name: "Harbour Lane Press" });
    await user.selectOptions(screen.getByLabelText("Publisher"), "Harbour Lane Press");
    await user.selectOptions(screen.getByLabelText("Language"), "English");
    await user.selectOptions(screen.getByLabelText("Format"), "Paperback");
    await user.type(screen.getByLabelText("Minimum price (₹)"), "100");
    await user.type(screen.getByLabelText("Maximum price (₹)"), "500.50");
    await user.selectOptions(screen.getByLabelText("Sort by"), "Price (low to high)");
    await user.click(screen.getByRole("button", { name: "Apply filters" }));

    await waitFor(() => expect(router.state.location.search).toContain("q=lantern"));
    const applied = new URLSearchParams(router.state.location.search);
    expect(Object.fromEntries(applied)).toEqual({
      q: "lantern",
      categoryId: ids.fictionCategory,
      publisherId: ids.harbourPublisher,
      language: "en",
      format: "PAPERBACK",
      minPrice: "100",
      maxPrice: "500.5",
      sort: "price,asc",
    });
    await waitFor(() => expect(searches.at(-1)?.get("q")).toBe("lantern"));
    expect(Object.fromEntries(searches.at(-1) ?? [])).toEqual({
      q: "lantern",
      categoryId: ids.fictionCategory,
      publisherId: ids.harbourPublisher,
      language: "en",
      format: "PAPERBACK",
      minPrice: "100",
      maxPrice: "500.5",
      sort: "price,asc",
      page: "0",
      size: "20",
    });

    await user.click(await screen.findByRole("link", { name: "Next page" }));
    expect(await screen.findByRole("link", { name: "Orbit of Quiet Stars" })).toBeInTheDocument();
    expect(screen.getByText("Page 2 of 2")).toBeInTheDocument();
    expect(searches.at(-1)?.get("page")).toBe("1");
    const resultsUrl = `${router.state.location.pathname}${router.state.location.search}`;

    await user.click(screen.getByRole("link", { name: "Orbit of Quiet Stars" }));
    await screen.findByRole("heading", { level: 1, name: "Orbit of Quiet Stars" });
    await user.click(screen.getByRole("link", { name: "Back to results" }));

    await screen.findByText("Page 2 of 2");
    expect(`${router.state.location.pathname}${router.state.location.search}`).toBe(resultsUrl);
    expect(screen.getByLabelText("Search books")).toHaveValue("lantern");
    expect(screen.getByLabelText("Sort by")).toHaveValue("price,asc");
  });

  it("shows an explicit empty state when nothing matches", async () => {
    recordSearches(() => bookPage([]));
    server.use(...filterOptionHandlers());
    renderApp("/books?q=nothing-matches");

    expect(await screen.findByRole("heading", { name: "No books match your search" })).toBeInTheDocument();
    expect(screen.getByText("0 books found")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Clear all filters" })).toHaveAttribute("href", "/books");
  });

  it("drops unsupported or invalid link values and says so", async () => {
    const searches = recordSearches(() => bookPage([bookSummary()]));
    server.use(...filterOptionHandlers());
    renderApp("/books?q=lantern&categoryId=not-a-uuid&sort=popularity&page=-1&minPrice=abc&tracking=1");

    expect(await screen.findByText(/some values in this link were not recognised/i)).toBeInTheDocument();
    await screen.findByText("1 book found");
    expect(Object.fromEntries(searches.at(-1) ?? [])).toEqual({
      q: "lantern",
      page: "0",
      size: "20",
      sort: "title,asc",
    });
  });

  it("rejects an inverted price range before searching", async () => {
    const searches = recordSearches(() => bookPage([bookSummary()]));
    server.use(...filterOptionHandlers());
    const { user, router } = renderApp("/books");
    await screen.findByText("1 book found");
    const requestsBefore = searches.length;

    await user.type(screen.getByLabelText("Minimum price (₹)"), "500");
    await user.type(screen.getByLabelText("Maximum price (₹)"), "100");
    await user.click(screen.getByRole("button", { name: "Apply filters" }));

    const maxPrice = screen.getByLabelText("Maximum price (₹)");
    expect(maxPrice).toHaveAttribute("aria-invalid", "true");
    expect(maxPrice).toHaveAccessibleDescription(/maximum price must be at least the minimum price/i);
    expect(maxPrice).toHaveFocus();
    expect(router.state.location.search).toBe("");
    expect(searches).toHaveLength(requestsBefore);
  });

  it("shows unavailable books and missing authors without inventing stock or names", async () => {
    recordSearches(() => bookPage([bookSummary({ authors: [], available: false, startingPrice: { amount: 349, currency: "INR" } })]));
    server.use(...filterOptionHandlers());
    renderApp("/books");

    const card = (await screen.findByRole("link", { name: "The Lantern Archive" })).closest("article");
    expect(card).not.toBeNull();
    const result = within(card as HTMLElement);
    expect(result.getByText("Author not listed")).toBeInTheDocument();
    expect(result.getByText("Currently unavailable")).toBeInTheDocument();
    expect(result.getByText("From ₹349.00")).toBeInTheDocument();
    expect(card).not.toHaveTextContent(/\d+ (left|in stock)/i);
  });

  it("reports a rejected search instead of showing stale results", async () => {
    server.use(
      ...filterOptionHandlers(),
      http.get("*/api/v1/books", () =>
        HttpResponse.json(problem(400, "VALIDATION_FAILED", "Invalid request", "Price range is invalid."), {
          status: 400,
        }),
      ),
    );
    renderApp("/books");

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("Check your request");
    expect(alert).toHaveTextContent("Price range is invalid.");
    expect(screen.queryByText(/books? found/)).not.toBeInTheDocument();
  });
});
