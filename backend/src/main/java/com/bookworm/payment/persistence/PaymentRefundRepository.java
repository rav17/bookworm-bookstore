package com.bookworm.payment.persistence;

import com.bookworm.payment.model.PaymentRefund;
import com.bookworm.payment.model.PaymentRefundOperation;
import com.bookworm.payment.model.PaymentRefundStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, UUID> {

    Optional<PaymentRefund> findByPayment_IdAndOperationAndIdempotencyKey(
            UUID paymentId, PaymentRefundOperation operation, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select refund
            from PaymentRefund refund
            where refund.payment.id = :paymentId
              and refund.operation = :operation
              and refund.idempotencyKey = :idempotencyKey
            """)
    Optional<PaymentRefund> findForUpdateByPaymentIdAndOperationAndIdempotencyKey(
            @Param("paymentId") UUID paymentId,
            @Param("operation") PaymentRefundOperation operation,
            @Param("idempotencyKey") String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select refund from PaymentRefund refund where refund.id = :refundId")
    Optional<PaymentRefund> findForUpdateById(@Param("refundId") UUID refundId);

    @Query("""
            select coalesce(sum(refund.amount), 0)
            from PaymentRefund refund
            where refund.payment.id = :paymentId
              and refund.status in :statuses
            """)
    BigDecimal sumAmountsByPaymentIdAndStatusIn(
            @Param("paymentId") UUID paymentId, @Param("statuses") List<PaymentRefundStatus> statuses);

    @EntityGraph(attributePaths = "payment")
    @Query("""
            select refund
            from PaymentRefund refund
            where refund.status in :statuses
            order by refund.updatedAt, refund.id
            """)
    List<PaymentRefund> findPendingForReconciliation(
            @Param("statuses") List<PaymentRefundStatus> statuses,
            org.springframework.data.domain.Pageable pageable);
}
