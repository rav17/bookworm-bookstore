package com.bookworm.member.web;

import com.bookworm.cart.service.CartTransferService;
import com.bookworm.contract.api.AuthenticationApi;
import com.bookworm.contract.model.CreateSessionRequest;
import com.bookworm.contract.model.MemberProfile;
import com.bookworm.member.account.MemberProfileData;
import com.bookworm.member.account.MemberProfileService;
import com.bookworm.platform.error.InvalidCredentialsException;
import com.bookworm.platform.security.MemberPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthenticationController implements AuthenticationApi {

    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final MemberProfileService profileService;
    private final CartTransferService cartTransferService;
    private final HttpServletRequest request;
    private final HttpServletResponse response;

    public AuthenticationController(
            AuthenticationManager authenticationManager,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository,
            MemberProfileService profileService,
            CartTransferService cartTransferService,
            HttpServletRequest request,
            HttpServletResponse response) {
        this.authenticationManager = authenticationManager;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
        this.profileService = profileService;
        this.cartTransferService = cartTransferService;
        this.request = request;
        this.response = response;
    }

    @Override
    public ResponseEntity<MemberProfile> createSession(CreateSessionRequest createSessionRequest) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(
                    createSessionRequest.getUsername(), createSessionRequest.getPassword()));
        } catch (BadCredentialsException | DisabledException invalidCredentials) {
            throw new InvalidCredentialsException();
        }

        request.getSession(true);
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        HttpSession session = request.getSession(false);
        if (session != null) {
            if (!(authentication.getPrincipal() instanceof MemberPrincipal principal)) {
                throw new IllegalStateException("Authenticated principal does not include a member identifier");
            }
            cartTransferService.transferGuestBasket(session, principal.memberId());
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        MemberProfileData profile = profileService.getCurrentMember();
        return ResponseEntity.ok(toContract(profile));
    }

    @Override
    public ResponseEntity<Void> getCsrfToken() {
        Object csrfAttribute = request.getAttribute(CsrfToken.class.getName());
        if (!(csrfAttribute instanceof CsrfToken)) {
            csrfAttribute = request.getAttribute("_csrf");
        }
        if (!(csrfAttribute instanceof CsrfToken token)) {
            throw new IllegalStateException("The CSRF token request attribute is unavailable");
        }
        token.getToken();
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> logout() {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        csrfTokenRepository.saveToken(null, request, response);
        return ResponseEntity.noContent().build();
    }

    private static MemberProfile toContract(MemberProfileData profile) {
        MemberProfile response = new MemberProfile(profile.id(), profile.username());
        response.setContactEmail(profile.contactEmail());
        return response;
    }
}
