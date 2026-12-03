package com.bookworm.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/**
 * FR-018: the agreed feature areas are the application modules, and the real code keeps their
 * boundaries. {@link GuardMetaTest} proves that the same verification fails, and names the offending
 * dependency, when a boundary is crossed.
 */
class ModuleBoundaryTest {

    private static final Map<String, String> BUSINESS_AREAS = Map.of(
            "member", "Member",
            "store", "Store",
            "catalog", "Catalog",
            "order", "Order",
            "payment", "Payment",
            "shipping", "Shipping");

    private static final Map<String, String> SHARED_AREAS = Map.of(
            "platform", "Platform",
            "contract", "Contract");

    // Imports production classes only (Modulith's default), so test packages cannot become modules.
    private final ApplicationModules modules = ApplicationModules.of(BookWormApplication.class);

    @Test
    @DisplayName("the real code has no module cycles and no access to another area's internals")
    void realCodeRespectsModuleBoundaries() {
        modules.verify();
    }

    @Test
    @DisplayName("the modules are exactly the six business areas plus platform and contract")
    void detectedModulesAreTheAgreedAreas() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "member", "store", "catalog", "order", "payment", "shipping", "platform", "contract");
    }

    @Test
    @DisplayName("business areas are closed modules; platform and contract are open")
    void moduleTypesAndDisplayNames() {
        BUSINESS_AREAS.forEach((identifier, displayName) -> {
            ApplicationModule module = modules.getModuleByName(identifier).orElseThrow();
            assertThat(module.getDisplayName()).as(identifier).isEqualTo(displayName);
            assertThat(module.isOpen()).as(identifier + " is closed").isFalse();
        });
        SHARED_AREAS.forEach((identifier, displayName) -> {
            ApplicationModule module = modules.getModuleByName(identifier).orElseThrow();
            assertThat(module.getDisplayName()).as(identifier).isEqualTo(displayName);
            assertThat(module.isOpen()).as(identifier + " is open").isTrue();
        });
    }
}
