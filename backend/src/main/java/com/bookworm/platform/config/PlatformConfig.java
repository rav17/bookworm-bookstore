package com.bookworm.platform.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
public class PlatformConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
