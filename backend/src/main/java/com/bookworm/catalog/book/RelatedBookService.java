package com.bookworm.catalog.book;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.contract.model.BookSummary;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RelatedBookService {

    private final RelatedBookRepository relatedBooks;
    private final BookSearchRepository books;
    private final BookAccessService bookAccess;

    public RelatedBookService(
            RelatedBookRepository relatedBooks, BookSearchRepository books, BookAccessService bookAccess) {
        this.relatedBooks = relatedBooks;
        this.books = books;
        this.bookAccess = bookAccess;
    }

    @Transactional(readOnly = true)
    public List<BookSummary> list(UUID bookId) {
        return list(bookId, null);
    }

    @Transactional(readOnly = true)
    public List<BookSummary> list(UUID bookId, UUID memberId) {
        BookAccessService.ReadContext accessContext = bookAccess.readContext(memberId);
        if (!relatedBooks.existsReadableBook(bookId, accessContext)) {
            throw new ResourceNotFoundException();
        }
        List<UUID> relatedIds = relatedBooks.findRelatedBookIds(bookId, accessContext);
        Map<UUID, BookSearchData> summaries = books.findSummaries(relatedIds, accessContext).stream()
                .collect(Collectors.toMap(BookSearchData::id, Function.identity()));
        return relatedIds.stream()
                .map(summaries::get)
                .filter(Objects::nonNull)
                .map(BookSummaryMapper::toContract)
                .toList();
    }
}
