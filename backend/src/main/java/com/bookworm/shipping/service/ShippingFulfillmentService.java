package com.bookworm.shipping.service;

import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.shipping.api.FulfillmentService;
import com.bookworm.shipping.api.ReturnShipmentData;
import com.bookworm.shipping.api.ReturnShipmentProgressData;
import com.bookworm.shipping.api.ShipmentData;
import com.bookworm.shipping.model.Shipment;
import com.bookworm.shipping.model.ShipmentStatus;
import com.bookworm.shipping.persistence.ShipmentRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShippingFulfillmentService implements FulfillmentService {

    private final ShipmentRepository shipments;
    private final ShipmentOperationsService operations;
    private final ReturnShipmentService returnShipments;
    private final DeliveryEstimatePolicy estimates;
    private final Clock clock;

    public ShippingFulfillmentService(
            ShipmentRepository shipments,
            ShipmentOperationsService operations,
            ReturnShipmentService returnShipments,
            DeliveryEstimatePolicy estimates,
            Clock clock) {
        this.shipments = shipments;
        this.operations = operations;
        this.returnShipments = returnShipments;
        this.estimates = estimates;
        this.clock = clock;
    }

    @Override
    public Optional<com.bookworm.shipping.api.DeliveryEstimateData> estimate(String postalCode, String countryCode) {
        return estimates.estimate(postalCode, countryCode);
    }

    @Override
    @Transactional
    public void createPending(ShipmentData shipment) {
        if (shipments.existsByOrderId(shipment.orderId())) {
            return;
        }
        shipments.saveAndFlush(new Shipment(shipment, clock.instant()));
    }

    @Override
    @Transactional
    public void activateOnPayment(UUID orderId) {
        shipments.findForUpdateByOrderId(orderId).ifPresent(shipment -> shipment.activate(clock.instant()));
    }

    @Override
    @Transactional
    public void cancelReady(UUID orderId) {
        shipments.findForUpdateByOrderId(orderId).ifPresent(shipment -> {
            if (shipment.status() == ShipmentStatus.SHIPPED || shipment.status() == ShipmentStatus.DELIVERED) {
                throw new ResourceConflictException();
            }
            if (shipment.status() == ShipmentStatus.PENDING_PAYMENT) {
                throw new ResourceConflictException();
            }
            shipment.cancelReady(clock.instant());
        });
    }

    @Override
    @Transactional
    public void cancelPendingPayment(UUID orderId) {
        shipments.findForUpdateByOrderId(orderId)
                .filter(shipment -> shipment.status() == ShipmentStatus.PENDING_PAYMENT)
                .ifPresent(shipment -> shipment.cancelBeforeShipment(clock.instant()));
    }

    @Override
    @Transactional
    public com.bookworm.shipping.api.ShipmentProgressData recordProgress(
            UUID orderId, UUID operatorId, String idempotencyKey, String status, String reference) {
        return operations.record(orderId, operatorId, idempotencyKey, status, reference);
    }

    @Override
    public Optional<String> returnInstructions() {
        return returnShipments.instructions();
    }

    @Override
    @Transactional
    public ReturnShipmentData createReturnShipment(UUID returnRequestId, String instructions) {
        return returnShipments.create(returnRequestId, instructions);
    }

    @Override
    @Transactional
    public ReturnShipmentProgressData recordReturnProgress(
            UUID returnRequestId, UUID operatorId, String idempotencyKey, String status, String reference) {
        return returnShipments.record(returnRequestId, operatorId, idempotencyKey, status, reference);
    }

    @Override
    @Transactional
    public void closeReturnShipment(UUID returnRequestId) {
        returnShipments.close(returnRequestId);
    }
}
