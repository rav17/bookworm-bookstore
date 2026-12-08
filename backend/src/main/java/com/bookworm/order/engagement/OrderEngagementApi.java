package com.bookworm.order.engagement;

import java.util.List;
import java.util.UUID;

public interface OrderEngagementApi {

    List<UUID> qualifyingPurchasedBookIds(UUID memberId);

    boolean hasQualifyingPurchase(UUID memberId, UUID bookId);
}
