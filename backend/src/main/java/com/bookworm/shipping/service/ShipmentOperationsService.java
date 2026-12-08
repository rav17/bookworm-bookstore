package com.bookworm.shipping.service;

import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.shipping.api.ShipmentProgressData;
import com.bookworm.shipping.model.Shipment;
import com.bookworm.shipping.model.ShipmentEvent;
import com.bookworm.shipping.model.ShipmentStatus;
import com.bookworm.shipping.persistence.ShipmentEventRepository;
import com.bookworm.shipping.persistence.ShipmentRepository;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentOperationsService {

    private final ShipmentRepository shipments;
    private final ShipmentEventRepository events;
    private final Clock clock;

    public ShipmentOperationsService(ShipmentRepository shipments, ShipmentEventRepository events, Clock clock) {
        this.shipments = shipments;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public ShipmentProgressData record(
            UUID orderId, UUID operatorId, String idempotencyKey, String status, String reference) {
        Shipment shipment = shipments.findForUpdateByOrderId(orderId).orElseThrow(ResourceNotFoundException::new);
        String fingerprint = fingerprint(status, reference);
        var existing = events.findByShipmentIdAndOperatorMemberIdAndIdempotencyKey(
                shipment.id(), operatorId, idempotencyKey);
        if (existing.isPresent()) {
            ShipmentEvent event = existing.orElseThrow();
            if (!event.requestFingerprint().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            return progress(orderId, event, false);
        }

        ShipmentStatus target;
        try {
            target = ShipmentStatus.valueOf(status);
        } catch (IllegalArgumentException invalid) {
            throw new ResourceConflictException();
        }
        Instant occurredAt = clock.instant();
        boolean transitioned = switch (target) {
            case SHIPPED -> shipment.markShipped(occurredAt);
            case DELIVERED -> shipment.markDelivered(occurredAt);
            default -> false;
        };
        if (!transitioned) {
            throw new ResourceConflictException();
        }

        ShipmentEvent event = events.saveAndFlush(new ShipmentEvent(
                shipment.id(), operatorId, idempotencyKey, fingerprint, target, occurredAt, reference));
        return progress(orderId, event, true);
    }

    private static ShipmentProgressData progress(UUID orderId, ShipmentEvent event, boolean newlyRecorded) {
        return new ShipmentProgressData(orderId, event.status().name(), event.occurredAt(), newlyRecorded);
    }

    private static String fingerprint(String status, String reference) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            write(canonical, "bookworm-shipment-event-v1");
            write(canonical, status);
            write(canonical, reference);
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the shipment progress request", impossible);
        }
    }

    private static void write(DataOutputStream output, String value) throws IOException {
        if (value == null) {
            output.writeInt(-1);
            return;
        }
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }
}
