import { Link, useLocation } from "react-router";
import { formatAuthors, formatPrice } from "../../shared/lib/format";
import type { BookSummary } from "./catalogApi";

/** Links carry the current location so the detail page can offer a way back to it. */
export function BookGrid({ books, ariaLabel }: { books: readonly BookSummary[]; ariaLabel?: string }) {
  const location = useLocation();
  const from = `${location.pathname}${location.search}`;
  return (
    <ul className="book-grid" aria-label={ariaLabel}>
      {books.map((book) => (
        <li key={book.id}>
          <article className="book-card">
            <h3 className="book-card__title">
              <Link to={`/books/${encodeURIComponent(book.id)}`} state={{ from }}>
                {book.title}
              </Link>
            </h3>
            <p className="book-card__authors">{formatAuthors(book.authors)}</p>
            <p className="book-card__publisher muted">{book.publisherName}</p>
            <p className="book-card__price">From {formatPrice(book.startingPrice)}</p>
            <p className={book.available ? "availability" : "availability availability--unavailable"}>
              {book.available ? "In stock" : "Currently unavailable"}
            </p>
          </article>
        </li>
      ))}
    </ul>
  );
}
