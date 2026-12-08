package com.bookworm.member.address;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberAddressRepository extends JpaRepository<MemberAddress, UUID> {

    List<MemberAddress> findAllByMember_IdOrderByCreatedAtAsc(UUID memberId);

    Optional<MemberAddress> findByMember_IdAndId(UUID memberId, UUID id);

    boolean existsByMember_IdAndId(UUID memberId, UUID id);

    @Modifying(flushAutomatically = true)
    @Query("""
            update MemberAddress address
            set address.isDefault = false, address.updatedAt = :updatedAt
            where address.member.id = :memberId and address.isDefault = true
            """)
    int clearDefaultForMember(@Param("memberId") UUID memberId, @Param("updatedAt") Instant updatedAt);
}
