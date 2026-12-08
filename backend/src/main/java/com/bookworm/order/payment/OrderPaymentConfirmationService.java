package com.bookworm.order.payment;

import java.util.UUID;

public interface OrderPaymentConfirmationService {

    ConfirmationOutcome confirm(UUID orderId);

    enum ConfirmationOutcome {
        CONFIRMED,
        ALREADY_CONFIRMED,
        INVALID_TRANSITION,
        EXPIRED
    }
}
