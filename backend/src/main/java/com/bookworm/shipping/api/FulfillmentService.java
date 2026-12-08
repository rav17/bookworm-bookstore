package com.bookworm.shipping.api;

import java.util.Optional;
import java.util.UUID;
import com.bookworm.shipping.api.ReturnShipmentData;
import com.bookworm.shipping.api.ReturnShipmentProgressData;

public interface FulfillmentService {

    Optional<DeliveryEstimateData> estimate(String postalCode, String countryCode);

    void createPending(ShipmentData shipment);

    void activateOnPayment(UUID orderId);

    void cancelReady(UUID orderId);

    void cancelPendingPayment(UUID orderId);

    ShipmentProgressData recordProgress(
            UUID orderId, UUID operatorId, String idempotencyKey, String status, String reference);

    Optional<String> returnInstructions();

    ReturnShipmentData createReturnShipment(UUID returnRequestId, String instructions);

    ReturnShipmentProgressData recordReturnProgress(
            UUID returnRequestId, UUID operatorId, String idempotencyKey, String status, String reference);

    void closeReturnShipment(UUID returnRequestId);
}
