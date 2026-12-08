package com.bookworm.catalog.book;

import com.bookworm.contract.model.BookSummary;
import com.bookworm.contract.model.Price;

public final class BookSummaryMapper {

    private static final String CURRENCY = "INR";

    private BookSummaryMapper() {}

    public static BookSummary toContract(BookSearchData book) {
        return new BookSummary(
                book.id(),
                book.title(),
                book.authors(),
                book.publisherName(),
                new Price(book.startingPrice(), CURRENCY),
                book.available());
    }
}
