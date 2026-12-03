package com.bookworm.platform.docs;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the human-readable contract under /docs, in local development only. The application's own
 * folder comes first so its swagger-initializer.js replaces the webjar's sample-spec initializer;
 * the contract file itself is copied into that folder at build time.
 */
@Profile("local")
@Configuration(proxyBeanMethods = false)
public class DocsResourceConfig implements WebMvcConfigurer {

    private final String swaggerUiVersion;

    DocsResourceConfig(@Value("${swagger-ui.version}") String swaggerUiVersion) {
        this.swaggerUiVersion = swaggerUiVersion;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/docs/**")
                .addResourceLocations(
                        "classpath:/docs/", "classpath:/META-INF/resources/webjars/swagger-ui/" + swaggerUiVersion + "/");
    }
}
