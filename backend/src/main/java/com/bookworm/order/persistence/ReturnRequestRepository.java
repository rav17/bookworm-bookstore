package com.bookworm.order.persistence;

import com.bookworm.order.model.ReturnRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, UUID> {

    @EntityGraph(attributePaths = "lines")
    Optional<ReturnRequest> findByOrderIdAndMemberIdAndIdempotencyKey(
            UUID orderId, UUID memberId, String idempotencyKey);

    @EntityGraph(attributePaths = "lines")
    Optional<ReturnRequest> findByOrderIdAndRequestFingerprint(UUID orderId, String requestFingerprint);

    @EntityGraph(attributePaths = "lines")
    List<ReturnRequest> findAllByOrderIdAndMemberIdOrderByRequestedAtAscIdAsc(UUID orderId, UUID memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from ReturnRequest request where request.id = :id")
    Optional<ReturnRequest> findForUpdateById(@Param("id") UUID id);
}
