package com.bookworm.shipping.persistence;

import com.bookworm.shipping.model.ReturnShipment;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReturnShipmentRepository extends JpaRepository<ReturnShipment, UUID> {

    Optional<ReturnShipment> findByReturnRequestId(UUID returnRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select shipment from ReturnShipment shipment where shipment.returnRequestId = :returnRequestId")
    Optional<ReturnShipment> findForUpdateByReturnRequestId(@Param("returnRequestId") UUID returnRequestId);
}
