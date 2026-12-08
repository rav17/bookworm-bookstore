package com.bookworm.order.payment;

import java.util.UUID;

public interface OrderPaymentContextService {

    OrderPaymentContext getForPayment(UUID memberId, UUID orderId);
}
