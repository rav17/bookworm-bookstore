package com.bookworm.catalog.book;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.contract.model.BookPage;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookSearchService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;
    private final BookSearchRepository books;
    private final BookAccessService bookAccess;

    public BookSearchService(BookSearchRepository books, BookAccessService bookAccess) {
        this.books = books;
        this.bookAccess = bookAccess;
    }

    @Transactional(readOnly = true)
    public BookPage search(UUID categoryId, Integer page, Integer size) {
        return search(null, categoryId, null, null, null, null, null, page, size, "title,asc", null);
    }

    @Transactional(readOnly = true)
    public BookPage search(
            String query,
            UUID categoryId,
            UUID publisherId,
            String language,
            String format,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer page,
            Integer size,
            String sort) {
        return search(query, categoryId, publisherId, language, format, minPrice, maxPrice, page, size, sort, null);
    }

    @Transactional(readOnly = true)
    public BookPage search(
            String query,
            UUID categoryId,
            UUID publisherId,
            String language,
            String format,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer page,
            Integer size,
            String sort,
            UUID memberId) {
        if (query != null && query.length() > 100) {
            throw new InvalidSearchCriteriaException();
        }
        if (minPrice != null && minPrice.signum() < 0
                || maxPrice != null && maxPrice.signum() < 0
                || minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new InvalidSearchCriteriaException();
        }

        int pageNumber = page == null ? DEFAULT_PAGE : page;
        int pageSize = size == null ? DEFAULT_SIZE : size;
        if (pageNumber < 0 || pageSize < 1 || pageSize > 100) {
            throw new InvalidSearchCriteriaException();
        }
        BookSearchCriteria.Sort searchSort = switch (sort == null ? "title,asc" : sort) {
            case "title,asc" -> BookSearchCriteria.Sort.TITLE_ASC;
            case "price,asc" -> BookSearchCriteria.Sort.PRICE_ASC;
            case "price,desc" -> BookSearchCriteria.Sort.PRICE_DESC;
            default -> throw new InvalidSearchCriteriaException();
        };
        BookSearchCriteria criteria = new BookSearchCriteria(
                query, categoryId, publisherId, language, format, minPrice, maxPrice, searchSort);
        Pageable pageable = PageRequest.of(pageNumber, pageSize);
        Page<BookSearchData> result = books.findPage(criteria, pageable, bookAccess.readContext(memberId));

        return new BookPage(
                result.getContent().stream().map(BookSummaryMapper::toContract).toList(),
                result.getNumber(),
                result.getSize(),
                Math.toIntExact(result.getTotalElements()),
                result.getTotalPages(),
                result.hasNext());
    }
}
