package com.bookworm.payment.persistence;

import com.bookworm.payment.model.PaymentSubmission;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentSubmissionRepository extends JpaRepository<PaymentSubmission, UUID> {

    Optional<PaymentSubmission> findByMemberIdAndOperationAndIdempotencyKey(
            UUID memberId, String operation, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select submission
            from PaymentSubmission submission
            where submission.memberId = :memberId
              and submission.operation = :operation
              and submission.idempotencyKey = :idempotencyKey
            """)
    Optional<PaymentSubmission> findForUpdateByMemberIdAndOperationAndIdempotencyKey(
            @Param("memberId") UUID memberId,
            @Param("operation") String operation,
            @Param("idempotencyKey") String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select submission from PaymentSubmission submission where submission.orderId = :orderId")
    List<PaymentSubmission> findForUpdateByOrderId(@Param("orderId") UUID orderId);
}
