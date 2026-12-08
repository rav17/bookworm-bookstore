package com.bookworm.shipping.persistence;

import com.bookworm.shipping.model.ShipmentEvent;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentEventRepository extends JpaRepository<ShipmentEvent, UUID> {

    Optional<ShipmentEvent> findByShipmentIdAndOperatorMemberIdAndIdempotencyKey(
            UUID shipmentId, UUID operatorMemberId, String idempotencyKey);
}
