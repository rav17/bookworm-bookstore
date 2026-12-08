package com.bookworm.catalog.book;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record BookDetailData(
        UUID id,
        String title,
        String description,
        List<AuthorData> authors,
        List<FormatData> formats,
        List<String> genres,
        String language,
        UUID publisherId,
        String publisherName,
        BigDecimal rating,
        Long copiesSold,
        LocalDate tentativeDeliveryDate,
        boolean available) {

    public record AuthorData(String name, String biography) {}

    public record FormatData(UUID id, String format, BigDecimal amount, String currency) {}
}
