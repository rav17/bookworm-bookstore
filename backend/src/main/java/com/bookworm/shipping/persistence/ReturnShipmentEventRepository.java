package com.bookworm.shipping.persistence;

import com.bookworm.shipping.model.ReturnShipmentEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnShipmentEventRepository extends JpaRepository<ReturnShipmentEvent, UUID> {

    Optional<ReturnShipmentEvent> findByReturnShipmentIdAndOperatorMemberIdAndIdempotencyKey(
            UUID returnShipmentId, UUID operatorMemberId, String idempotencyKey);
}
