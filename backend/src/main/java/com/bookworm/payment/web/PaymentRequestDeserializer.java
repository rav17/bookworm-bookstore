package com.bookworm.payment.web;

import com.bookworm.contract.model.PaymentRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;

public class PaymentRequestDeserializer extends ValueDeserializer<PaymentRequest> {

    @Override
    public PaymentRequest deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
        JsonNode node = context.readTree(parser);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isObject()) {
            throw DatabindException.from(parser, "Payment request must be a JSON object");
        }

        for (String field : node.propertyNames()) {
            if (!field.equals("method") && !field.equals("token")) {
                throw DatabindException.from(parser, "Payment request contains an unsupported property");
            }
        }

        PaymentRequest request = new PaymentRequest();
        JsonNode method = node.get("method");
        if (method != null && !method.isNull()) {
            if (!method.isTextual()) {
                throw DatabindException.from(parser, "Payment method must be a string");
            }
            try {
                request.setMethod(PaymentRequest.MethodEnum.fromValue(method.textValue()));
            } catch (IllegalArgumentException invalidMethod) {
                throw DatabindException.from(parser, "Payment method is unsupported");
            }
        }

        JsonNode token = node.get("token");
        if (token != null && !token.isNull()) {
            if (!token.isTextual()) {
                throw DatabindException.from(parser, "Payment token must be a string");
            }
            request.setToken(token.textValue());
        }
        return request;
    }
}
