package com.bookworm.engagement.recommendation;

import com.bookworm.catalog.engagement.CatalogRecommendationApi;
import com.bookworm.contract.model.BookSummary;
import com.bookworm.contract.model.RecommendationList;
import com.bookworm.order.engagement.OrderEngagementApi;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecommendationService {

    private static final int MAX_LIMIT = 100;

    private final OrderEngagementApi orders;
    private final CatalogRecommendationApi catalogue;

    public RecommendationService(OrderEngagementApi orders, CatalogRecommendationApi catalogue) {
        this.orders = orders;
        this.catalogue = catalogue;
    }

    @Transactional(readOnly = true)
    public RecommendationList recommend(UUID memberId, int requestedLimit) {
        int limit = Math.min(requestedLimit, MAX_LIMIT);
        List<UUID> purchasedBookIds = orders.qualifyingPurchasedBookIds(memberId);
        List<BookSummary> personalized = purchasedBookIds.isEmpty()
                ? List.of()
                : catalogue.recommendationCandidates(memberId, purchasedBookIds).stream()
                        .sorted(Comparator
                                .comparingLong(CatalogRecommendationApi.Candidate::matchingPurchaseCount)
                                .reversed()
                                .thenComparingInt(CatalogRecommendationApi.Candidate::firstDisplayOrder)
                                .thenComparing(candidate -> candidate.book().getId()))
                        .limit(limit)
                        .map(CatalogRecommendationApi.Candidate::book)
                        .toList();

        List<BookSummary> items = personalized.isEmpty()
                ? catalogue.curatedRecommendations(memberId).stream().limit(limit).toList()
                : personalized;
        return new RecommendationList(items);
    }
}
