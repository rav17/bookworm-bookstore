package com.bookworm.order.persistence;

import com.bookworm.order.model.Order;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Collection;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findByIdAndMemberId(UUID id, UUID memberId);

    boolean existsByIdAndMemberId(UUID id, UUID memberId);

    @EntityGraph(attributePaths = "lines")
    @Query("select o from Order o where o.id = :id and o.memberId = :memberId")
    Optional<Order> findWithLinesByIdAndMemberId(
            @Param("id") UUID id, @Param("memberId") UUID memberId);

    List<Order> findByMemberIdOrderByPlacedAtDescIdDesc(UUID memberId, Pageable pageable);

    long countByMemberId(UUID memberId);

    @Query(
            value = """
                    SELECT DISTINCT ol.book_id
                    FROM order_line ol
                    JOIN customer_order o ON o.id = ol.order_id
                    WHERE o.member_id = :memberId
                      AND o.status IN ('CONFIRMED', 'SHIPPED', 'DELIVERED')
                    ORDER BY ol.book_id
                    """,
            nativeQuery = true)
    List<UUID> findQualifyingPurchasedBookIds(@Param("memberId") UUID memberId);

    @Query(
            value = """
                    SELECT EXISTS (
                        SELECT 1
                        FROM order_line ol
                        JOIN customer_order o ON o.id = ol.order_id
                        WHERE o.member_id = :memberId
                          AND ol.book_id = :bookId
                          AND o.status IN ('CONFIRMED', 'SHIPPED', 'DELIVERED')
                    )
                    """,
            nativeQuery = true)
    boolean existsQualifyingPurchase(
            @Param("memberId") UUID memberId, @Param("bookId") UUID bookId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id and o.memberId = :memberId")
    Optional<Order> findForUpdateByIdAndMemberId(@Param("id") UUID id, @Param("memberId") UUID memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findForUpdateById(@Param("id") UUID id);

    @Query(
            value = """
                    SELECT id
                    FROM customer_order
                    WHERE status = 'PENDING_PAYMENT' AND expires_at <= :now
                    ORDER BY expires_at, id
                    LIMIT :batchSize
                    FOR UPDATE SKIP LOCKED
                    """,
            nativeQuery = true)
    List<UUID> findDueOrderIdsForUpdate(
            @Param("now") Instant now, @Param("batchSize") int batchSize);

    @Query(
            value = """
                    SELECT o.id
                    FROM customer_order o
                    WHERE o.status = 'PENDING_PAYMENT'
                      AND o.expires_at <= :now
                      AND EXISTS (
                          SELECT 1
                          FROM order_line ol
                          WHERE ol.order_id = o.id AND ol.book_id IN (:bookIds)
                      )
                    ORDER BY o.expires_at, o.id
                    LIMIT :batchSize
                    FOR UPDATE OF o SKIP LOCKED
                    """,
            nativeQuery = true)
    List<UUID> findDueOrderIdsForBooksForUpdate(
            @Param("now") Instant now,
            @Param("bookIds") Collection<UUID> bookIds,
            @Param("batchSize") int batchSize);
}
