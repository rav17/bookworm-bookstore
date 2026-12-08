package com.bookworm.catalog.book;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record BookSearchData(
        UUID id, String title, List<String> authors, String publisherName, BigDecimal startingPrice, boolean available) {}
