package com.bookworm.platform.web;

import com.bookworm.platform.config.AppProperties;
import com.bookworm.platform.error.ProblemWriter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
public class BoundedBodyConfig {

    @Bean
    FilterRegistrationBean<BoundedBodyFilter> boundedBodyFilterRegistration(
            AppProperties properties, JsonMapper jsonMapper) {
        FilterRegistrationBean<BoundedBodyFilter> registration = new FilterRegistrationBean<>(
                new BoundedBodyFilter(properties.http().maxBodyBytes(), new ProblemWriter(jsonMapper)));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}
