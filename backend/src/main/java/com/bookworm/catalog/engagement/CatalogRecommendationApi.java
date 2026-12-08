package com.bookworm.catalog.engagement;

import com.bookworm.contract.model.BookSummary;
import java.util.List;
import java.util.UUID;

public interface CatalogRecommendationApi {

    List<Candidate> recommendationCandidates(UUID memberId, List<UUID> purchasedBookIds);

    List<BookSummary> curatedRecommendations(UUID memberId);

    record Candidate(BookSummary book, long matchingPurchaseCount, int firstDisplayOrder) {}
}
