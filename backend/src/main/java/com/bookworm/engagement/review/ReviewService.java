package com.bookworm.engagement.review;

import com.bookworm.catalog.engagement.CatalogVisibilityApi;
import com.bookworm.contract.model.BookReview;
import com.bookworm.contract.model.BookReviewWrite;
import com.bookworm.contract.model.ReviewPage;
import com.bookworm.order.engagement.OrderEngagementApi;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.time.Clock;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    private static final String MEMBER_BOOK_UNIQUE_CONSTRAINT = "uq_book_review_member_book";

    private final ReviewRepository reviews;
    private final OrderEngagementApi orders;
    private final CatalogVisibilityApi catalogue;
    private final Clock clock;

    public ReviewService(
            ReviewRepository reviews, OrderEngagementApi orders, CatalogVisibilityApi catalogue, Clock clock) {
        this.reviews = reviews;
        this.orders = orders;
        this.catalogue = catalogue;
        this.clock = clock;
    }

    @Transactional
    public BookReview submit(UUID memberId, UUID bookId, BookReviewWrite request) {
        requireReadableBook(memberId, bookId);
        if (!orders.hasQualifyingPurchase(memberId, bookId)) {
            throw new AccessDeniedException("A qualifying purchase is required to review this book");
        }
        if (reviews.existsByMemberIdAndBookId(memberId, bookId)) {
            throw new ResourceConflictException();
        }

        Review review = new Review(
                UUID.randomUUID(),
                memberId,
                bookId,
                request.getRating(),
                request.getReviewText(),
                clock.instant());
        try {
            reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException conflict) {
            if (violatesConstraint(conflict, MEMBER_BOOK_UNIQUE_CONSTRAINT)) {
                throw new ResourceConflictException();
            }
            throw conflict;
        }
        return toContract(review);
    }

    @Transactional(readOnly = true)
    public ReviewPage list(UUID memberId, UUID bookId, int pageNumber, int pageSize) {
        requireReadableBook(memberId, bookId);
        Page<Review> page = reviews.findByBookIdOrderByCreatedAtDescIdAsc(
                bookId, PageRequest.of(pageNumber, pageSize));
        ReviewPage response = new ReviewPage(
                pageNumber,
                pageSize,
                Math.toIntExact(page.getTotalElements()),
                page.getTotalPages(),
                page.hasNext(),
                page.getContent().stream().map(ReviewService::toContract).toList());
        var averageRating = reviews.averageRatingForBook(bookId);
        if (averageRating != null) {
            response.setAverageRating(averageRating);
        }
        return response;
    }

    private void requireReadableBook(UUID memberId, UUID bookId) {
        if (!catalogue.canRead(memberId, bookId)) {
            throw new ResourceNotFoundException();
        }
    }

    private static BookReview toContract(Review review) {
        BookReview response = new BookReview((int) review.rating());
        response.setReviewText(review.reviewText());
        return response;
    }

    private static boolean violatesConstraint(Throwable failure, String expectedConstraint) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && expectedConstraint.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
