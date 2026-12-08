import { useId, useState, type FormEvent } from "react";
import { Link, useNavigate } from "react-router";
import { EmptyState, ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { BookGrid } from "./BookGrid";
import { useCatalogHome, type HomeSection } from "./catalogApi";
import { catalogSearchHref, defaultSort, maxQueryLength } from "./catalogSearch";
import "./catalog.css";

function QuickSearch() {
  const [query, setQuery] = useState("");
  const navigate = useNavigate();
  const id = useId();

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const q = query.trim();
    void navigate(catalogSearchHref({ ...(q ? { q } : {}), sort: defaultSort, page: 0 }));
  }

  return (
    <form className="quick-search" role="search" aria-label="Quick search" onSubmit={handleSubmit}>
      <label htmlFor={id}>Search by title, author or publisher</label>
      <div className="quick-search__row">
        <input
          id={id}
          type="search"
          value={query}
          maxLength={maxQueryLength}
          autoComplete="off"
          onChange={(event) => setQuery(event.target.value)}
        />
        <button type="submit" className="button">
          Search
        </button>
      </div>
    </form>
  );
}

function CuratedSection({ section }: { section: HomeSection }) {
  const headingId = `home-section-${section.key.toLowerCase()}`;
  return (
    <section className="home-section" aria-labelledby={headingId}>
      <h2 id={headingId}>{section.title}</h2>
      {section.key === "RECOMMENDED" ? (
        <p className="muted">Curated by Book Worm for every shopper; not based on your order history.</p>
      ) : null}
      {section.items.length === 0 ? (
        <p className="muted">No books are listed in this section right now.</p>
      ) : (
        <BookGrid books={section.items} />
      )}
    </section>
  );
}

export function HomePage() {
  const home = useCatalogHome();

  let content;
  if (home.isPending) {
    content = <LoadingState label="Loading featured books…" />;
  } else if (home.isError) {
    content = <ErrorState error={home.error} onRetry={() => void home.refetch()} />;
  } else if (home.data.sections.length === 0) {
    content = (
      <EmptyState title="No featured books right now">
        <p>
          <Link to="/books">Browse all books</Link>
        </p>
      </EmptyState>
    );
  } else {
    content = home.data.sections.map((section) => <CuratedSection key={section.key} section={section} />);
  }

  return (
    <>
      <title>Book Worm | Discover books</title>
      <section className="home-hero" aria-labelledby="home-heading">
        <h1 id="home-heading">Find your next book</h1>
        <p>Explore curated picks or search the catalogue. Prices are shown in Indian rupees.</p>
        <QuickSearch />
      </section>
      {content}
    </>
  );
}
