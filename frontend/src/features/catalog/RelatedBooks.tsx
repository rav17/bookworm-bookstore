import { ErrorState, LoadingState } from "../../shared/ui/AsyncState";
import { BookGrid } from "./BookGrid";
import { useRelatedBooks } from "./catalogApi";
import "./catalog.css";

export function RelatedBooks({ bookId }: { bookId: string }) {
  const related = useRelatedBooks(bookId);

  let content;
  if (related.isPending) {
    content = <LoadingState label="Loading related books…" />;
  } else if (related.isError) {
    content = <ErrorState error={related.error} onRetry={() => void related.refetch()} />;
  } else if (related.data.length === 0) {
    content = <p className="muted">No related books are listed for this title.</p>;
  } else {
    content = <BookGrid books={related.data} />;
  }

  return (
    <section className="related-books" aria-labelledby="related-books-heading">
      <h2 id="related-books-heading">Related books</h2>
      {content}
    </section>
  );
}
