package com.bookworm.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bookwormfixture.violation.modules.ModulesFixture;
import bookwormfixture.violation.modules.alpha.AlphaService;
import bookwormfixture.violation.modules.beta.BetaService;
import bookwormfixture.violation.modules.beta.internal.BetaInternals;
import bookwormfixture.violation.rules.RuleBreaker;
import bookwormfixture.violation.rules.repository.BookRepository;
import bookwormfixture.violation.rules.web.BookEntity;
import bookwormfixture.violation.rules.web.LeakyController;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

/**
 * FR-018, SC-005, spec US6 scenario 2: the guards can fail. The module verification used by
 * {@link ModuleBoundaryTest} and every rule checked by {@link ArchitectureRulesTest} report a
 * deliberately violating fixture and name the offending dependency, so a silent pass cannot hide a
 * broken guard.
 */
class GuardMetaTest {

    // Modulith skips test classes by default, and the fixture lives in test sources.
    private static final ImportOption INCLUDE_TEST_CLASSES = location -> true;

    private static final JavaClasses RULE_FIXTURES = new ClassFileImporter()
            .importPackages("bookwormfixture.violation.rules");

    @Test
    @DisplayName("module verification rejects internal access and a cycle, naming the offending dependency")
    void moduleVerificationFailsOnTheFixture() {
        ApplicationModules fixture = ApplicationModules.of(ModulesFixture.class, INCLUDE_TEST_CLASSES);

        assertThat(fixture.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("alpha", "beta");
        // verify() runs once per cached instance, so it is called exactly once here.
        assertThatThrownBy(fixture::verify)
                .isInstanceOf(Violations.class)
                .hasMessageContaining("Module 'alpha' depends on non-exposed type "
                        + BetaInternals.class.getName() + " within module 'beta'")
                .hasMessageContaining(AlphaService.class.getName())
                .hasMessageContaining("Cycle detected: Slice ")
                .hasMessageContaining("Field <" + BetaService.class.getName() + ".alpha> has type <"
                        + AlphaService.class.getName() + ">");
    }

    @Test
    @DisplayName("the controller rule reports a web class using JPA, a repository and an entity")
    void controllerRuleFires() {
        assertReports(ArchitectureRules.CONTROLLERS_DO_NOT_USE_PERSISTENCE,
                LeakyController.class.getName(),
                target("jakarta.persistence.EntityManager"),
                target(BookRepository.class.getName()),
                target(BookEntity.class.getName()));
    }

    @Test
    @DisplayName("the entity rule reports an entity in a web package")
    void entityRuleFires() {
        assertReports(ArchitectureRules.NO_ENTITIES_IN_WEB_PACKAGES, "Class " + target(BookEntity.class.getName()));
    }

    @Test
    @DisplayName("the field-injection rule reports an @Autowired field")
    void fieldInjectionRuleFires() {
        assertReports(ArchitectureRules.NO_FIELD_INJECTION, "Field " + target(RuleBreaker.class.getName() + ".clock"));
    }

    @Test
    @DisplayName("the clock rule reports Instant.now(), LocalDateTime.now() and System.currentTimeMillis()")
    void clockRuleFires() {
        assertReports(ArchitectureRules.TIME_COMES_FROM_THE_CLOCK,
                target("java.time.Instant.now()"),
                target("java.time.LocalDateTime.now()"),
                target("java.lang.System.currentTimeMillis()"));
    }

    @Test
    @DisplayName("the standard-streams rule reports System.out and java.lang.IO")
    void standardStreamsRuleFires() {
        assertReports(ArchitectureRules.NO_STANDARD_STREAMS,
                target("java.lang.System.out"),
                target("java.lang.IO.println(java.lang.Object)"));
    }

    /**
     * ArchUnit writes each code unit it reports in angle brackets. Matching the bracketed form keeps a
     * name that only appears inside another member's signature from satisfying the check.
     */
    private static String target(String codeUnit) {
        return "<" + codeUnit + ">";
    }

    private static void assertReports(ArchRule rule, String... expectedFragments) {
        EvaluationResult result = rule.evaluate(RULE_FIXTURES);

        assertThat(result.hasViolation()).as(rule.getDescription()).isTrue();
        assertThat(String.join("\n", result.getFailureReport().getDetails())).contains(expectedFragments);
    }
}
