package com.bookworm.order.persistence;

import com.bookworm.order.model.ReturnDecisionEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnDecisionEventRepository extends JpaRepository<ReturnDecisionEvent, UUID> {

    Optional<ReturnDecisionEvent> findByReturnRequestIdAndOperatorMemberIdAndIdempotencyKey(
            UUID returnRequestId, UUID operatorMemberId, String idempotencyKey);

    boolean existsByReturnRequestId(UUID returnRequestId);
}
