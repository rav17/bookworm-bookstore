import { Link, useSearchParams } from "react-router";
import { formatCount } from "../../shared/lib/format";
import { EmptyState, ErrorState } from "../../shared/ui/AsyncState";
import { BookGrid } from "./BookGrid";
import { useBookSearch } from "./catalogApi";
import { CatalogFilters } from "./CatalogFilters";
import { catalogSearchHref, parseCatalogSearch, toCatalogSearchParams } from "./catalogSearch";
import "./catalog.css";

export function CatalogPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const { search, ignored } = parseCatalogSearch(searchParams);
  const results = useBookSearch(search);

  let summary = "";
  if (results.isPending) {
    summary = "Loading books…";
  } else if (results.isSuccess) {
    const total = results.data.totalItems;
    summary = `${formatCount(total)} ${total === 1 ? "book" : "books"} found`;
  }

  let content = null;
  if (results.isError) {
    content = (
      <ErrorState error={results.error} onRetry={() => void results.refetch()}>
        <p>
          <Link to="/books">Clear all filters</Link>
        </p>
      </ErrorState>
    );
  } else if (results.isSuccess) {
    const { items, page, totalItems, totalPages, hasNext } = results.data;
    if (items.length === 0) {
      content =
        totalItems === 0 ? (
          <EmptyState title="No books match your search">
            <p>Try different words, widen the price range or remove a filter.</p>
            <p>
              <Link to="/books">Clear all filters</Link>
            </p>
          </EmptyState>
        ) : (
          <EmptyState title="This page has no results">
            <p>
              <Link to={catalogSearchHref({ ...search, page: 0 })}>Go to the first page of results</Link>
            </p>
          </EmptyState>
        );
    } else {
      content = (
        <>
          <BookGrid books={items} />
          {totalPages > 1 ? (
            <nav className="pagination" aria-label="Pagination">
              {search.page > 0 ? (
                <Link rel="prev" to={catalogSearchHref({ ...search, page: search.page - 1 })}>
                  Previous page
                </Link>
              ) : null}
              <p>
                Page {page + 1} of {totalPages}
              </p>
              {hasNext ? (
                <Link rel="next" to={catalogSearchHref({ ...search, page: search.page + 1 })}>
                  Next page
                </Link>
              ) : null}
            </nav>
          ) : null}
        </>
      );
    }
  }

  return (
    <>
      <title>Browse books | Book Worm</title>
      <h1>Browse books</h1>
      {ignored ? (
        <p className="status-message status-message--warning">
          Some values in this link were not recognised and have been ignored.
        </p>
      ) : null}
      <CatalogFilters
        key={searchParams.toString()}
        initial={search}
        onApply={(filters) => setSearchParams(toCatalogSearchParams({ ...filters, page: 0 }))}
      />
      <section className="catalog-results" aria-labelledby="catalog-results-heading">
        <h2 id="catalog-results-heading">Results</h2>
        <p className="results-summary" role="status">
          {summary}
        </p>
        {content}
      </section>
    </>
  );
}
