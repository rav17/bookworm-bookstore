package com.bookworm.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.implement;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.core.domain.properties.CanBeAnnotated.Predicates.metaAnnotatedWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.library.GeneralCodingRules;
import jakarta.persistence.Entity;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Controller;

/**
 * Structural rules that Spring Modulith's module verification does not cover (FR-018, standards
 * section 10). {@link ArchitectureRulesTest} checks them against the production code and
 * {@link GuardMetaTest} proves each one reports a deliberately violating fixture.
 */
final class ArchitectureRules {

    /** Anything in a web package, any Spring MVC controller, and any implementation of a generated API interface. */
    static final DescribedPredicate<JavaClass> CONTROLLERS = resideInAPackage("..web..")
            .or(metaAnnotatedWith(Controller.class))
            .or(implement(resideInAPackage("com.bookworm.contract.api").and(simpleNameEndingWith("Api"))))
            .as("controllers");

    static final ArchRule CONTROLLERS_DO_NOT_USE_PERSISTENCE = noClasses()
            .that(CONTROLLERS)
            .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "..repository..")
            .orShould().dependOnClassesThat().areAnnotatedWith(Entity.class)
            .because("controllers reach data through services and never expose JPA entities (research R-05)");

    static final ArchRule NO_ENTITIES_IN_WEB_PACKAGES = noClasses()
            .that().resideInAPackage("..web..")
            .should().beAnnotatedWith(Entity.class)
            .because("no entity appears in a web package (data-model section 6)");

    static final ArchRule NO_FIELD_INJECTION = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    static final ArchRule TIME_COMES_FROM_THE_CLOCK = noClasses()
            .should().callMethod(Instant.class, "now")
            .orShould().callMethod(LocalDateTime.class, "now")
            .orShould().callMethod(LocalDate.class, "now")
            .orShould().callMethod(OffsetDateTime.class, "now")
            .orShould().callMethod(ZonedDateTime.class, "now")
            .orShould().callMethod(System.class, "currentTimeMillis")
            .because("time comes from the Clock bean so tests can fix it");

    // ArchUnit 1.4.2's standard-streams rule predates java.lang.IO (Java 25); the second rule closes that gap.
    static final ArchRule NO_STANDARD_STREAMS = CompositeArchRule
            .of(GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS)
            .and(noClasses()
                    .should().dependOnClassesThat().haveFullyQualifiedName("java.lang.IO")
                    .because("output goes through the logger, which redacts and correlates it"));

    private ArchitectureRules() {
    }
}
