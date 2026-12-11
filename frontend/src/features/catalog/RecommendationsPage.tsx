import { Link, useLocation } from "react-router";
import { useSession } from "../../app/sessionContext";
import { ApiError, describeError } from "../../shared/api/errors";
import { EmptyState, LoadingState } from "../../shared/ui/AsyncState";
import { BookGrid } from "./BookGrid";
import { useMemberRecommendations } from "./catalogApi";

export function RecommendationsPage() {
  const session = useSession();
  const location = useLocation();

  if (session.status === "guest") {
    const returnTo = `${location.pathname}${location.search}`;
    return (
      <section aria-labelledby="recommendations-heading">
        <title>Sign in to view recommendations | Book Worm</title>
        <h1 id="recommendations-heading">Sign in to view your recommendations</h1>
        <p><Link to="/sign-in" state={{ returnTo }}>Sign in</Link></p>
        <p><Link to="/books">Browse books</Link></p>
      </section>
    );
  }
  if (session.status !== "member") {
    return <LoadingState label="Checking your session…" />;
  }

  return <MemberRecommendations key={session.member.id} memberId={session.member.id} />;
}

function MemberRecommendations({ memberId }: { memberId: string }) {
  const recommendations = useMemberRecommendations(memberId);

  if (recommendations.isPending) {
    return <LoadingState label="Loading your recommendations…" />;
  }
  if (recommendations.isError) {
    if (recommendations.error instanceof ApiError && recommendations.error.status === 401) {
      return (
        <section aria-labelledby="recommendations-heading">
          <title>Sign in to view recommendations | Book Worm</title>
          <h1 id="recommendations-heading">Sign in to view your recommendations</h1>
          <Link to="/sign-in" state={{ returnTo: "/recommendations" }}>Sign in</Link>
        </section>
      );
    }

    const error = describeError(recommendations.error);
    return (
      <section aria-labelledby="recommendations-heading">
        <title>Recommendations unavailable | Book Worm</title>
        <h1 id="recommendations-heading">Book recommendations</h1>
        <div className="state state--error" role="alert">
          <h2>{error.title}</h2>
          <p>{error.message}</p>
          <button type="button" className="button" onClick={() => void recommendations.refetch()}>
            Try again
          </button>
        </div>
      </section>
    );
  }

  if (recommendations.data.items.length === 0) {
    return (
      <section aria-labelledby="recommendations-heading">
        <title>Book recommendations | Book Worm</title>
        <h1 id="recommendations-heading">Book recommendations</h1>
        <EmptyState title="No recommendations right now">
          <p role="status">There are no book suggestions to show right now.</p>
          <Link className="button" to="/books">Browse books</Link>
        </EmptyState>
      </section>
    );
  }

  return (
    <section aria-labelledby="recommendations-heading">
      <title>Book recommendations | Book Worm</title>
      <h1 id="recommendations-heading">Book recommendations</h1>
      <p className="muted">Suggestions may reflect eligible order history or curated picks.</p>
      <BookGrid books={recommendations.data.items} ariaLabel="Your recommendations" />
    </section>
  );
}
