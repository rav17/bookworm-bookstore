package com.bookworm.payment.api;

public interface PaymentOrderRefundService {

    int processPending(int batchSize);
}
