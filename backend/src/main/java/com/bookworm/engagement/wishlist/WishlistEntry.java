package com.bookworm.engagement.wishlist;

import java.time.Instant;
import java.util.UUID;

public record WishlistEntry(UUID memberId, UUID bookId, Instant createdAt) {}
