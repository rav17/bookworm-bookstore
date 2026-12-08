package com.bookworm.cart.persistence;

import com.bookworm.cart.model.MemberCart;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberCartRepository extends JpaRepository<MemberCart, UUID> {

    @EntityGraph(attributePaths = "lines")
    Optional<MemberCart> findByMemberId(UUID memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "lines")
    @Query("select distinct cart from MemberCart cart where cart.memberId = :memberId")
    Optional<MemberCart> findForUpdateByMemberId(@Param("memberId") UUID memberId);
}
