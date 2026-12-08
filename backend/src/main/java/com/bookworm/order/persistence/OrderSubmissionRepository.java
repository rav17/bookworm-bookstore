package com.bookworm.order.persistence;

import com.bookworm.order.model.OrderSubmission;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderSubmissionRepository extends JpaRepository<OrderSubmission, UUID> {

    Optional<OrderSubmission> findByMemberIdAndOperationAndIdempotencyKey(
            UUID memberId, String operation, String idempotencyKey);
}
