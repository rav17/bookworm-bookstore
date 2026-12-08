package com.bookworm.payment.web;

import com.bookworm.contract.api.PaymentsApi;
import com.bookworm.contract.model.PaymentRequest;
import com.bookworm.contract.model.PaymentResult;
import com.bookworm.platform.security.MemberPrincipal;
import com.bookworm.payment.service.PaymentApplicationService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentController implements PaymentsApi {

    private final PaymentApplicationService payments;

    public PaymentController(PaymentApplicationService payments) {
        this.payments = payments;
    }

    @Override
    public ResponseEntity<PaymentResult> payForOrder(
            String idempotencyKey, UUID orderId, PaymentRequest paymentRequest) {
        PaymentResult result = payments.pay(currentMemberId(), orderId, idempotencyKey, paymentRequest);
        if (result.getStatus() == PaymentResult.StatusEnum.PROCESSING
                || result.getStatus() == PaymentResult.StatusEnum.COMPENSATION_PENDING) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(result);
        }
        return ResponseEntity.ok(result);
    }

    private static UUID currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        if (authentication.getPrincipal() instanceof MemberPrincipal principal) {
            return principal.memberId();
        }
        throw new AccessDeniedException("The authenticated principal is not a member");
    }
}
