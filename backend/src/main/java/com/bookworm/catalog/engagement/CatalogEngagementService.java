package com.bookworm.catalog.engagement;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.catalog.book.BookSearchRepository;
import com.bookworm.catalog.book.BookSummaryMapper;
import com.bookworm.contract.model.BookSummary;
import com.bookworm.contract.model.WriterSummary;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogEngagementService implements CatalogEngagementApi {

    private final BookSearchRepository books;
    private final BookAccessService bookAccess;
    private final CatalogEngagementRepository engagement;

    public CatalogEngagementService(
            BookSearchRepository books, BookAccessService bookAccess, CatalogEngagementRepository engagement) {
        this.books = books;
        this.bookAccess = bookAccess;
        this.engagement = engagement;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookSummary> findVisibleBooks(UUID memberId, List<UUID> bookIds) {
        if (bookIds.isEmpty()) {
            return List.of();
        }
        return books.findSummaries(bookIds, bookAccess.readContext(memberId)).stream()
                .map(BookSummaryMapper::toContract)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<WriterSummary> findWriters(List<UUID> writerIds) {
        return engagement.findWriters(writerIds);
    }
}
