import type { ReactNode } from "react";
import { Link, useLocation, useParams } from "react-router";
import { isNotFoundError } from "../../shared/api/errors";
import {
  formatCalendarDate,
  formatCount,
  isUuid,
  languageLabel,
  safeInternalPath,
} from "../../shared/lib/format";
import { ErrorState, LoadingState, NotFoundState } from "../../shared/ui/AsyncState";
import { RelatedBooks } from "../catalog";
import { AddToBasketForm } from "./AddToBasketForm";
import { useBookDetail, type BookDetail } from "./productApi";
import "./product.css";

interface BackLink {
  to: string;
  label: string;
}

function backLinkFrom(state: unknown): BackLink {
  const from =
    typeof state === "object" && state !== null && "from" in state ? safeInternalPath(state.from) : null;
  if (!from) {
    return { to: "/books", label: "Browse all books" };
  }
  if (from === "/") {
    return { to: from, label: "Back to home" };
  }
  if (from === "/books" || from.startsWith("/books?")) {
    return { to: from, label: "Back to results" };
  }
  if (from.startsWith("/books/")) {
    return { to: from, label: "Back to previous book" };
  }
  return { to: from, label: "Back" };
}

const authorList = new Intl.ListFormat("en", { style: "long", type: "conjunction" });

function Fact({ term, children }: { term: string; children: ReactNode }) {
  return (
    <div className="product-facts__item">
      <dt>{term}</dt>
      <dd>{children}</dd>
    </div>
  );
}

function curatedRating(rating: number | undefined): string {
  if (rating === undefined || !Number.isFinite(rating)) {
    return "Not available";
  }
  return `${rating.toFixed(1)} out of 5 (Book Worm curated rating, not a member review average)`;
}

function deliveryEstimate(date: string | undefined): string {
  const formatted = date ? formatCalendarDate(date) : null;
  return formatted ? `${formatted} (an estimate, not a guarantee)` : "Not available";
}

function BookNotFound({ back }: { back: BackLink }) {
  return (
    <NotFoundState title="Book not found">
      <title>Book not found | Book Worm</title>
      <p>This book does not exist or is not available to you.</p>
      <p>
        <Link className="page-back-link" to={back.to}>{back.label}</Link>
      </p>
    </NotFoundState>
  );
}

function BookDetailView({ book, back }: { book: BookDetail; back: BackLink }) {
  const authorNames = book.authors.map((author) => author.name);
  return (
    <article className="product" aria-labelledby="product-title">
      <title>{`${book.title} | Book Worm`}</title>
      <p>
        <Link className="page-back-link" to={back.to}>{back.label}</Link>
      </p>
      <h1 id="product-title">{book.title}</h1>
      <p className="product__authors">
        {authorNames.length > 0 ? `by ${authorList.format(authorNames)}` : "Author not listed"}
      </p>

      <div className="product__layout">
        <div className="product__info">
          <p className="product__description">{book.description}</p>
          <dl className="product-facts">
            <Fact term="Publisher">{book.publisher.name}</Fact>
            <Fact term="Language">{languageLabel(book.language)}</Fact>
            <Fact term="Genres">{book.genres.length > 0 ? book.genres.join(", ") : "Not available"}</Fact>
            <Fact term="Curated rating">{curatedRating(book.rating)}</Fact>
            <Fact term="Copies sold">{book.copiesSold === undefined ? "Not available" : formatCount(book.copiesSold)}</Fact>
            <Fact term="Estimated delivery">{deliveryEstimate(book.tentativeDeliveryDate)}</Fact>
            <Fact term="Availability">{book.available ? "In stock" : "Currently unavailable"}</Fact>
          </dl>
        </div>

        <section className="product__purchase" aria-labelledby="add-to-basket-heading">
          <h2 id="add-to-basket-heading">Add to basket</h2>
          {!book.available ? (
            <p className="status-message status-message--warning">
              This book is currently unavailable and cannot be added to your basket.
            </p>
          ) : book.formats.length === 0 ? (
            <p className="status-message status-message--warning">No purchasable formats are listed for this book.</p>
          ) : (
            <AddToBasketForm key={book.id} book={book} />
          )}
        </section>
      </div>

      <section className="product__authors-section" aria-labelledby="authors-heading">
        <h2 id="authors-heading">{book.authors.length === 1 ? "About the author" : "About the authors"}</h2>
        {book.authors.length === 0 ? <p className="muted">No author information is listed.</p> : null}
        {book.authors.map((author) => (
          <div key={author.name} className="author">
            <h3>{author.name}</h3>
            <p className={author.biography ? undefined : "muted"}>{author.biography ?? "Biography unavailable."}</p>
          </div>
        ))}
      </section>

      <RelatedBooks bookId={book.id} />
    </article>
  );
}

export function ProductDetailPage() {
  const { bookId = "" } = useParams();
  const location = useLocation();
  const book = useBookDetail(bookId);
  const back = backLinkFrom(location.state);

  // Not-found wins over cached data so restricted details are never shown after access is lost.
  if (!isUuid(bookId) || isNotFoundError(book.error)) {
    return <BookNotFound back={back} />;
  }
  if (book.isPending) {
    return <LoadingState label="Loading book details…" />;
  }
  if (book.isError) {
    return <ErrorState error={book.error} onRetry={() => void book.refetch()} />;
  }
  return <BookDetailView book={book.data} back={back} />;
}
