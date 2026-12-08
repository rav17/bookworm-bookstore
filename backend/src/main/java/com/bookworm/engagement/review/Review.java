package com.bookworm.engagement.review;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "book_review",
        indexes = @Index(name = "idx_book_review_book_created", columnList = "book_id, created_at DESC, id"),
        uniqueConstraints = @UniqueConstraint(
                name = "uq_book_review_member_book",
                columnNames = {"member_id", "book_id"}))
public class Review {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "book_id", nullable = false, updatable = false)
    private UUID bookId;

    @Column(name = "rating", nullable = false, updatable = false)
    private short rating;

    @Column(name = "review_text", length = 100, updatable = false)
    private String reviewText;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Review() {}

    Review(UUID id, UUID memberId, UUID bookId, int rating, String reviewText, Instant createdAt) {
        this.id = id;
        this.memberId = memberId;
        this.bookId = bookId;
        this.rating = (short) rating;
        this.reviewText = reviewText;
        this.createdAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public UUID memberId() {
        return memberId;
    }

    public UUID bookId() {
        return bookId;
    }

    public short rating() {
        return rating;
    }

    public String reviewText() {
        return reviewText;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
