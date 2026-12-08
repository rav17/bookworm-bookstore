package com.bookworm.catalog.engagement;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.catalog.book.BookSearchData;
import com.bookworm.catalog.book.BookSearchRepository;
import com.bookworm.catalog.book.BookSummaryMapper;
import com.bookworm.catalog.home.HomeSectionRepository;
import com.bookworm.contract.model.BookSummary;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogRecommendationService implements CatalogRecommendationApi {

    private final CatalogRecommendationRepository recommendations;
    private final BookSearchRepository books;
    private final HomeSectionRepository homeSections;
    private final BookAccessService bookAccess;

    public CatalogRecommendationService(
            CatalogRecommendationRepository recommendations,
            BookSearchRepository books,
            HomeSectionRepository homeSections,
            BookAccessService bookAccess) {
        this.recommendations = recommendations;
        this.books = books;
        this.homeSections = homeSections;
        this.bookAccess = bookAccess;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Candidate> recommendationCandidates(UUID memberId, List<UUID> purchasedBookIds) {
        if (purchasedBookIds.isEmpty()) {
            return List.of();
        }
        BookAccessService.ReadContext accessContext = bookAccess.readContext(memberId);
        List<CatalogRecommendationRepository.CandidateRank> ranks =
                recommendations.findCandidateRanks(purchasedBookIds, accessContext);
        Map<UUID, BookSearchData> summaries = books.findSummaries(
                        ranks.stream().map(CatalogRecommendationRepository.CandidateRank::bookId).toList(),
                        accessContext)
                .stream()
                .collect(Collectors.toMap(BookSearchData::id, Function.identity()));

        return ranks.stream()
                .map(rank -> {
                    BookSearchData summary = summaries.get(rank.bookId());
                    return summary == null
                            ? null
                            : new Candidate(
                                    BookSummaryMapper.toContract(summary),
                                    rank.matchingPurchaseCount(),
                                    rank.firstDisplayOrder());
                })
                .filter(candidate -> candidate != null)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookSummary> curatedRecommendations(UUID memberId) {
        List<UUID> curatedBookIds = homeSections.findPopulatedSections().stream()
                .filter(section -> section.key().equals("RECOMMENDED"))
                .findFirst()
                .map(section -> section.bookIds())
                .orElse(List.of());
        if (curatedBookIds.isEmpty()) {
            return List.of();
        }

        BookAccessService.ReadContext accessContext = bookAccess.readContext(memberId);
        Map<UUID, BookSearchData> summaries = books.findSummaries(curatedBookIds, accessContext).stream()
                .collect(Collectors.toMap(BookSearchData::id, Function.identity()));
        return curatedBookIds.stream()
                .map(summaries::get)
                .filter(summary -> summary != null)
                .map(BookSummaryMapper::toContract)
                .toList();
    }
}
