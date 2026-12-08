package com.bookworm.payment.api;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

@NamedInterface("refunds")
public interface PaymentRefundService {

    PaymentRefundResult refund(UUID paymentAttemptId, UUID idempotencyKey, BigDecimal amount);
}
