package com.bookworm.catalog.home;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.catalog.book.BookSearchData;
import com.bookworm.catalog.book.BookSearchRepository;
import com.bookworm.catalog.book.BookSummaryMapper;
import com.bookworm.contract.model.HomeResponse;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogueHomeService {

    private final HomeSectionRepository sections;
    private final BookSearchRepository books;
    private final BookAccessService bookAccess;

    public CatalogueHomeService(
            HomeSectionRepository sections, BookSearchRepository books, BookAccessService bookAccess) {
        this.sections = sections;
        this.books = books;
        this.bookAccess = bookAccess;
    }

    @Transactional(readOnly = true)
    public HomeResponse getHome() {
        return getHome(null);
    }

    @Transactional(readOnly = true)
    public HomeResponse getHome(UUID memberId) {
        BookAccessService.ReadContext accessContext = bookAccess.readContext(memberId);
        List<HomeSectionData> configuredSections = sections.findPopulatedSections();
        LinkedHashSet<UUID> orderedBookIds = new LinkedHashSet<>();
        configuredSections.forEach(section -> orderedBookIds.addAll(section.bookIds()));
        List<UUID> bookIds = List.copyOf(orderedBookIds);
        Map<UUID, BookSearchData> summaries = books.findSummaries(bookIds, accessContext).stream()
                .collect(Collectors.toMap(BookSearchData::id, Function.identity()));

        List<com.bookworm.contract.model.HomeSection> result = new ArrayList<>();
        for (HomeSectionData section : configuredSections) {
            List<com.bookworm.contract.model.BookSummary> items = section.bookIds().stream()
                    .map(summaries::get)
                    .filter(summary -> summary != null)
                    .map(BookSummaryMapper::toContract)
                    .toList();
            if (!items.isEmpty()) {
                result.add(new com.bookworm.contract.model.HomeSection(
                        com.bookworm.contract.model.HomeSection.KeyEnum.valueOf(section.key()),
                        section.title(),
                        items));
            }
        }
        return new HomeResponse(result);
    }
}
