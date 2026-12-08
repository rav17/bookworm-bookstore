package com.bookworm.cart.persistence;

import com.bookworm.cart.model.GuestCartTransfer;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuestCartTransferRepository extends JpaRepository<GuestCartTransfer, UUID> {

    @Modifying
    @Query(
            value = """
                    INSERT INTO guest_cart_transfer (guest_basket_id, member_id, transferred_at)
                    VALUES (:guestBasketId, :memberId, :transferredAt)
                    ON CONFLICT (guest_basket_id) DO NOTHING
                    """,
            nativeQuery = true)
    int insertIfAbsent(
            @Param("guestBasketId") UUID guestBasketId,
            @Param("memberId") UUID memberId,
            @Param("transferredAt") Instant transferredAt);
}
