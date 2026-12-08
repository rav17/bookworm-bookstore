package com.bookworm.order.persistence;

import com.bookworm.order.model.CancellationRequest;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CancellationRequestRepository extends JpaRepository<CancellationRequest, UUID> {

    Optional<CancellationRequest> findByOrderIdAndMemberId(UUID orderId, UUID memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select cancellation from CancellationRequest cancellation where cancellation.id = :id")
    Optional<CancellationRequest> findForUpdateById(@Param("id") UUID id);
}
