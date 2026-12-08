package com.bookworm.order.web;

import com.bookworm.contract.api.ReturnOperationsApi;
import com.bookworm.contract.model.OrderReturn;
import com.bookworm.contract.model.ReturnDecisionInput;
import com.bookworm.contract.model.ReturnShipmentProgressInput;
import com.bookworm.order.service.OrderReturnOperationsService;
import com.bookworm.platform.security.MemberPrincipal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAuthority('shipping:manage')")
public class ReturnOperationsController implements ReturnOperationsApi {

    private final OrderReturnOperationsService operations;

    public ReturnOperationsController(OrderReturnOperationsService operations) {
        this.operations = operations;
    }

    @Override
    public ResponseEntity<OrderReturn> recordReturnShipmentProgress(
            String idempotencyKey, UUID returnId, ReturnShipmentProgressInput input) {
        return ResponseEntity.ok(operations.recordShipmentProgress(
                returnId, operatorId(), idempotencyKey, input.getStatus().getValue(), input.getReference()));
    }

    @Override
    public ResponseEntity<OrderReturn> decideReturnAcceptance(
            String idempotencyKey, UUID returnId, ReturnDecisionInput input) {
        return ResponseEntity.ok(operations.decide(returnId, operatorId(), idempotencyKey, input.getDecision().getValue()));
    }

    private static UUID operatorId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof MemberPrincipal memberPrincipal) {
            return memberPrincipal.memberId();
        }
        throw new AccessDeniedException("The authenticated principal is not an operations member");
    }
}
