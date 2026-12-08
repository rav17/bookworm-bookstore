package com.bookworm.order.api;

import java.math.BigDecimal;
import java.util.UUID;

public record RefundWorkItem(
        UUID id,
        UUID orderId,
        UUID sourceId,
        RefundWorkSourceType sourceType,
        BigDecimal amount,
        String currencyCode,
        RefundWorkOutcome outcome) {}
