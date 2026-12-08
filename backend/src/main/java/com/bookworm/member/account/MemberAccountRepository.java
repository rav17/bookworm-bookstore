package com.bookworm.member.account;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberAccountRepository extends JpaRepository<MemberAccount, UUID> {

    Optional<MemberAccount> findByUsername(String username);

    boolean existsByUsername(String username);

    @Query("select member.id from MemberAccount member where member.username = :username")
    Optional<UUID> findIdByUsername(@Param("username") String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select member from MemberAccount member where member.id = :id")
    Optional<MemberAccount> findForUpdateById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"roles", "roles.authorities"})
    @Query("select distinct member from MemberAccount member where member.username = :username")
    Optional<MemberAccount> findForAuthenticationByUsername(@Param("username") String username);
}
