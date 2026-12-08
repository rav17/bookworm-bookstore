package com.bookworm.catalog.book;

import java.math.BigDecimal;
import java.util.UUID;

public record BookSearchCriteria(
        String query,
        UUID categoryId,
        UUID publisherId,
        String language,
        String format,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Sort sort) {

    public enum Sort {
        TITLE_ASC,
        PRICE_ASC,
        PRICE_DESC
    }
}
