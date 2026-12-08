package com.bookworm.member.account;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberProfileService {

    private final ObjectProvider<MemberAccountRepository> memberAccounts;

    public MemberProfileService(ObjectProvider<MemberAccountRepository> memberAccounts) {
        this.memberAccounts = memberAccounts;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('member:read')")
    public MemberProfileData getCurrentMember() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new AccessDeniedException("An authenticated member is required");
        }

        MemberAccount member = memberAccounts.getObject().findByUsername(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("The authenticated member no longer exists"));
        return new MemberProfileData(member.id(), member.username(), member.contactEmail());
    }
}
