package com.bookworm.shipping.service;

import com.bookworm.platform.error.IdempotencyKeyReusedException;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.shipping.api.ReturnShipmentData;
import com.bookworm.shipping.api.ReturnShipmentProgressData;
import com.bookworm.shipping.config.ShippingProperties;
import com.bookworm.shipping.model.ReturnShipment;
import com.bookworm.shipping.model.ReturnShipmentEvent;
import com.bookworm.shipping.model.ReturnShipmentStatus;
import com.bookworm.shipping.persistence.ReturnShipmentEventRepository;
import com.bookworm.shipping.persistence.ReturnShipmentRepository;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReturnShipmentService {

    private final ReturnShipmentRepository shipments;
    private final ReturnShipmentEventRepository events;
    private final ShippingProperties properties;
    private final Clock clock;

    public ReturnShipmentService(
            ReturnShipmentRepository shipments,
            ReturnShipmentEventRepository events,
            ShippingProperties properties,
            Clock clock) {
        this.shipments = shipments;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    public Optional<String> instructions() {
        return Optional.ofNullable(properties.getReturnInstructions()).map(String::strip).filter(value -> !value.isEmpty());
    }

    @Transactional
    public ReturnShipmentData create(UUID returnRequestId, String instructions) {
        if (instructions == null || instructions.isBlank() || instructions.length() > 2000) {
            throw new ResourceConflictException();
        }
        Optional<ReturnShipment> existing = shipments.findByReturnRequestId(returnRequestId);
        if (existing.isPresent()) {
            ReturnShipment shipment = existing.orElseThrow();
            if (!shipment.instructions().equals(instructions)) {
                throw new ResourceConflictException();
            }
            return data(shipment, false);
        }
        ReturnShipment shipment = shipments.saveAndFlush(new ReturnShipment(returnRequestId, instructions, clock.instant()));
        return data(shipment, true);
    }

    @Transactional
    public ReturnShipmentProgressData record(
            UUID returnRequestId, UUID operatorId, String idempotencyKey, String status, String reference) {
        ReturnShipment shipment = shipments.findForUpdateByReturnRequestId(returnRequestId)
                .orElseThrow(ResourceNotFoundException::new);
        String fingerprint = fingerprint(status, reference);
        Optional<ReturnShipmentEvent> existing = events.findByReturnShipmentIdAndOperatorMemberIdAndIdempotencyKey(
                shipment.id(), operatorId, idempotencyKey);
        if (existing.isPresent()) {
            ReturnShipmentEvent event = existing.orElseThrow();
            if (!event.requestFingerprint().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException();
            }
            return progress(returnRequestId, event, false);
        }

        ReturnShipmentStatus target;
        try {
            target = ReturnShipmentStatus.valueOf(status);
        } catch (IllegalArgumentException invalid) {
            throw new ResourceConflictException();
        }
        Instant occurredAt = clock.instant();
        boolean transitioned = switch (target) {
            case IN_TRANSIT -> shipment.markInTransit(occurredAt);
            case RECEIVED -> shipment.markReceived(occurredAt);
            default -> false;
        };
        if (!transitioned) {
            throw new ResourceConflictException();
        }
        ReturnShipmentEvent event = events.saveAndFlush(new ReturnShipmentEvent(
                shipment.id(), operatorId, idempotencyKey, fingerprint, target, occurredAt, reference));
        return progress(returnRequestId, event, true);
    }

    @Transactional
    public void close(UUID returnRequestId) {
        ReturnShipment shipment = shipments.findForUpdateByReturnRequestId(returnRequestId)
                .orElseThrow(ResourceNotFoundException::new);
        if (shipment.status() != ReturnShipmentStatus.CLOSED && !shipment.close(clock.instant())) {
            throw new ResourceConflictException();
        }
    }

    private static ReturnShipmentData data(ReturnShipment shipment, boolean newlyCreated) {
        return new ReturnShipmentData(
                shipment.returnRequestId(), shipment.status().name(), shipment.instructions(), newlyCreated);
    }

    private static ReturnShipmentProgressData progress(
            UUID returnRequestId, ReturnShipmentEvent event, boolean newlyRecorded) {
        return new ReturnShipmentProgressData(
                returnRequestId, event.status().name(), event.occurredAt(), newlyRecorded);
    }

    private static String fingerprint(String status, String reference) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream canonical = new DataOutputStream(bytes);
            write(canonical, "bookworm-return-shipment-event-v1");
            write(canonical, status);
            write(canonical, reference);
            canonical.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Could not encode the return shipment progress request", impossible);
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
