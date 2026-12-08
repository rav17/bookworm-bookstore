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
            "cart", "Cart",
            "order", "Order",
            "payment", "Payment",
            "shipping", "Shipping",
            "engagement", "Engagement");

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
    @DisplayName("the modules are exactly the eight business areas plus platform and contract")
    void detectedModulesAreTheAgreedAreas() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "member", "store", "catalog", "cart", "order", "payment", "shipping", "engagement",
                        "platform", "contract");
    }

    @Test
    @DisplayName("Cart depends on Catalog and Member depends on Cart")
    void cartAndMemberDependenciesAreExplicit() {
        ApplicationModule cart = modules.getModuleByName("cart").orElseThrow();
        ApplicationModule member = modules.getModuleByName("member").orElseThrow();

        assertThat(cart.getDirectDependencies(modules).containsModuleNamed("catalog")).isTrue();
        assertThat(member.getDirectDependencies(modules).containsModuleNamed("cart")).isTrue();
    }

    @Test
    @DisplayName("Order uses only named Cart, Catalog, and Member APIs and exposes its payment seam")
    void orderDependenciesUseNamedInterfaces() {
        ApplicationModule order = modules.getModuleByName("order").orElseThrow();

        assertThat(order.getNamedInterfaces().getByName("payment-confirmation")).isPresent();
        assertThat(order.getNamedInterfaces().getByName("refund-work")).isPresent();
        assertThat(modules.getModuleByName("cart")
                        .orElseThrow()
                        .getNamedInterfaces()
                        .getByName("order-checkout"))
                .isPresent();
        assertThat(modules.getModuleByName("catalog")
                        .orElseThrow()
                        .getNamedInterfaces()
                        .getByName("order-stock"))
                .isPresent();
        assertThat(modules.getModuleByName("member")
                        .orElseThrow()
                        .getNamedInterfaces()
                        .getByName("order-address"))
                .isPresent();

        assertThat(order.getAllowedDependencies(modules).stream()
                        .map(dependency -> {
                            var namedInterface = dependency.getTargetNamedInterface();
                            return dependency.getTargetModule().getIdentifier()
                                    + (namedInterface.isNamed() ? "::" + namedInterface.getName() : "");
                        }))
                .containsExactlyInAnyOrder(
                        "cart::order-checkout",
                        "catalog::order-stock",
                        "member::order-address",
                        "shipping::fulfillment",
                        "contract",
                        "platform");
    }

    @Test
    @DisplayName("Payment uses only named Order confirmation/refund-work, Contract, and Platform APIs")
    void paymentDependenciesUseNamedInterfaces() {
        ApplicationModule payment = modules.getModuleByName("payment").orElseThrow();
        ApplicationModule order = modules.getModuleByName("order").orElseThrow();

        assertThat(payment.getNamedInterfaces().getByName("refunds")).isPresent();
        assertThat(payment.getAllowedDependencies(modules).stream()
                        .map(dependency -> {
                            var namedInterface = dependency.getTargetNamedInterface();
                            return dependency.getTargetModule().getIdentifier()
                                    + (namedInterface.isNamed() ? "::" + namedInterface.getName() : "");
                        }))
                .containsExactlyInAnyOrder(
                        "order::payment-confirmation", "order::refund-work", "contract", "platform");
        assertThat(order.getDirectDependencies(modules).containsModuleNamed("payment")).isFalse();
    }

    @Test
    @DisplayName("Engagement depends only on the approved Catalog and Order named APIs")
    void engagementDependenciesUseNamedInterfaces() {
        ApplicationModule engagement = modules.getModuleByName("engagement").orElseThrow();

        assertThat(modules.getModuleByName("catalog")
                        .orElseThrow()
                        .getNamedInterfaces()
                        .getByName("engagement"))
                .isPresent();
        assertThat(modules.getModuleByName("order")
                        .orElseThrow()
                        .getNamedInterfaces()
                        .getByName("engagement"))
                .isPresent();
        assertThat(engagement.getAllowedDependencies(modules).stream()
                        .map(dependency -> {
                            var namedInterface = dependency.getTargetNamedInterface();
                            return dependency.getTargetModule().getIdentifier()
                                    + (namedInterface.isNamed() ? "::" + namedInterface.getName() : "");
                        }))
                .containsExactlyInAnyOrder("catalog::engagement", "order::engagement", "contract", "platform");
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
