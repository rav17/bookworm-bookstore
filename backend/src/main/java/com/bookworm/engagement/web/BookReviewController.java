package com.bookworm.engagement.web;

import com.bookworm.contract.api.ReviewsApi;
import com.bookworm.contract.model.BookReview;
import com.bookworm.contract.model.BookReviewWrite;
import com.bookworm.contract.model.ReviewPage;
import com.bookworm.engagement.review.ReviewService;
import com.bookworm.platform.security.MemberPrincipal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BookReviewController implements ReviewsApi {

    private final ReviewService reviews;

    public BookReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @Override
    public ResponseEntity<ReviewPage> listBookReviews(UUID bookId, Integer page, Integer size) {
        return ResponseEntity.ok(reviews.list(currentMemberId(), bookId, page, size));
    }

    @Override
    public ResponseEntity<BookReview> submitBookReview(UUID bookId, BookReviewWrite bookReviewWrite) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reviews.submit(requireCurrentMemberId(), bookId, bookReviewWrite));
    }

    private static UUID currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof MemberPrincipal memberPrincipal ? memberPrincipal.memberId() : null;
    }

    private static UUID requireCurrentMemberId() {
        UUID memberId = currentMemberId();
        if (memberId == null) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        return memberId;
    }
}
