package com.bookworm.payment.web;

import com.bookworm.contract.model.PaymentRequest;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.module.SimpleModule;

@Configuration(proxyBeanMethods = false)
public class PaymentJacksonConfiguration {

    @Bean
    JsonMapperBuilderCustomizer paymentRequestDeserializer() {
        return builder -> builder.addModule(
                new SimpleModule().addDeserializer(PaymentRequest.class, new PaymentRequestDeserializer()));
    }
}
