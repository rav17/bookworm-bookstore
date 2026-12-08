package com.bookworm.engagement.writer;

import java.time.Instant;
import java.util.UUID;

public record FollowedWriter(UUID memberId, UUID writerId, Instant createdAt) {}
