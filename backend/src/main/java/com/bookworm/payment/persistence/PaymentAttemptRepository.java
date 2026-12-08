package com.bookworm.payment.persistence;

import com.bookworm.payment.model.PaymentAttempt;
import com.bookworm.payment.model.PaymentAttemptStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, UUID> {

    Optional<PaymentAttempt> findBySubmission_Id(UUID submissionId);

    List<PaymentAttempt> findByOrderIdAndStatusIn(UUID orderId, List<PaymentAttemptStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select attempt from PaymentAttempt attempt where attempt.id = :paymentId")
    Optional<PaymentAttempt> findForUpdateById(@Param("paymentId") UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select attempt from PaymentAttempt attempt where attempt.orderId = :orderId")
    List<PaymentAttempt> findForUpdateByOrderId(@Param("orderId") UUID orderId);

    @Query("""
            select attempt
            from PaymentAttempt attempt
            where attempt.status in :statuses
            order by attempt.updatedAt, attempt.id
            """)
    List<PaymentAttempt> findPendingForReconciliation(
            @Param("statuses") List<PaymentAttemptStatus> statuses,
            org.springframework.data.domain.Pageable pageable);
}
