package com.bookworm.engagement.review;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    boolean existsByMemberIdAndBookId(UUID memberId, UUID bookId);

    Page<Review> findByBookIdOrderByCreatedAtDescIdAsc(UUID bookId, Pageable pageable);

    @Query(
            value = "SELECT ROUND(AVG(rating)::numeric, 2) FROM book_review WHERE book_id = :bookId",
            nativeQuery = true)
    BigDecimal averageRatingForBook(@Param("bookId") UUID bookId);
}
