package com.bookworm.member.address;

import com.bookworm.member.account.MemberAccount;
import com.bookworm.member.account.MemberAccountRepository;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberAddressService {

    private final ObjectProvider<MemberAddressRepository> addresses;
    private final ObjectProvider<MemberAccountRepository> memberAccounts;
    private final Clock clock;

    public MemberAddressService(
            ObjectProvider<MemberAddressRepository> addresses,
            ObjectProvider<MemberAccountRepository> memberAccounts,
            Clock clock) {
        this.addresses = addresses;
        this.memberAccounts = memberAccounts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('address:manage')")
    public List<MemberAddressData> list() {
        UUID memberId = currentMemberId();
        return addresses.getObject().findAllByMember_IdOrderByCreatedAtAsc(memberId).stream()
                .map(MemberAddress::toData)
                .toList();
    }

    @Transactional
    @PreAuthorize("hasAuthority('address:manage')")
    public MemberAddressData create(CreateMemberAddressCommand command) {
        UUID memberId = currentMemberId();
        MemberAccount member = memberAccounts.getObject().getReferenceById(memberId);
        Instant now = clock.instant();
        MemberAddress address = new MemberAddress(UUID.randomUUID(), member, command, now);
        return addresses.getObject().save(address).toData();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('address:manage')")
    public MemberAddressData get(UUID addressId) {
        UUID memberId = currentMemberId();
        return findOwned(memberId, addressId).toData();
    }

    @Transactional
    @PreAuthorize("hasAuthority('address:manage')")
    public MemberAddressData update(UUID addressId, UpdateMemberAddressCommand command) {
        UUID memberId = currentMemberId();
        MemberAddress address = findOwned(memberId, addressId);
        address.update(command, clock.instant());
        return address.toData();
    }

    @Transactional
    @PreAuthorize("hasAuthority('address:manage')")
    public void delete(UUID addressId) {
        UUID memberId = currentMemberId();
        addresses.getObject().delete(findOwned(memberId, addressId));
    }

    @Transactional
    @PreAuthorize("hasAuthority('address:manage')")
    public MemberAddressData setDefault(UUID addressId) {
        UUID memberId = currentMemberId();
        memberAccounts.getObject().findForUpdateById(memberId)
                .orElseThrow(() -> new UsernameNotFoundException("The authenticated member no longer exists"));
        if (!addresses.getObject().existsByMember_IdAndId(memberId, addressId)) {
            throw new ResourceNotFoundException();
        }

        Instant now = clock.instant();
        addresses.getObject().clearDefaultForMember(memberId, now);
        MemberAddress selected = findOwned(memberId, addressId);
        selected.setDefault(true, now);
        return selected.toData();
    }

    private MemberAddress findOwned(UUID memberId, UUID addressId) {
        return addresses.getObject().findByMember_IdAndId(memberId, addressId).orElseThrow(ResourceNotFoundException::new);
    }

    private UUID currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        return memberAccounts.getObject().findIdByUsername(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("The authenticated member no longer exists"));
    }
}
