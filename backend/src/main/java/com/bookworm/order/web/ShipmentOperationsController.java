package com.bookworm.order.web;

import com.bookworm.contract.api.OutboundShippingOperationsApi;
import com.bookworm.contract.model.ShipmentProgress;
import com.bookworm.contract.model.ShipmentProgressInput;
import com.bookworm.order.service.OrderShipmentProgressTransactionService;
import com.bookworm.platform.idempotency.IdempotencyKeyNormalizer;
import com.bookworm.platform.security.MemberPrincipal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAuthority('shipping:manage')")
public class ShipmentOperationsController implements OutboundShippingOperationsApi {

    private final OrderShipmentProgressTransactionService progress;

    public ShipmentOperationsController(OrderShipmentProgressTransactionService progress) {
        this.progress = progress;
    }

    @Override
    public ResponseEntity<ShipmentProgress> recordShipmentProgress(
            String idempotencyKey, UUID orderId, ShipmentProgressInput shipmentProgressInput) {
        UUID operatorId = operatorId();
        var result = progress.record(
                orderId,
                operatorId,
                IdempotencyKeyNormalizer.normalize(idempotencyKey),
                shipmentProgressInput.getStatus().getValue(),
                shipmentProgressInput.getReference());
        return ResponseEntity.ok(new ShipmentProgress(
                result.orderId(),
                ShipmentProgress.StatusEnum.valueOf(result.status()),
                OffsetDateTime.ofInstant(result.occurredAt(), ZoneOffset.UTC)));
    }

    private static UUID operatorId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof MemberPrincipal memberPrincipal) {
            return memberPrincipal.memberId();
        }
        throw new AccessDeniedException("The authenticated principal is not an operations member");
    }
}
