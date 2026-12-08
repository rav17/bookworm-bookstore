package com.bookworm.catalog.book;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

@NamedInterface("cart-offers")
public record CartOfferData(
        UUID bookId,
        UUID bookFormatId,
        String formatCode,
        BigDecimal unitPrice,
        String currency,
        int availableQuantity,
        boolean physical) {}
