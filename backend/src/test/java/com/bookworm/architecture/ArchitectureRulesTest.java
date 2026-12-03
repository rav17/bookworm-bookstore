package com.bookworm.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** FR-018, standards section 10: the production code obeys every rule in {@link ArchitectureRules}. */
class ArchitectureRulesTest {

    // Production classes only: Spring tests legitimately use field injection, and fixtures break rules on purpose.
    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.bookworm");

    @Test
    @DisplayName("the controller selection includes the contracted health controller and the error controller")
    void controllerSelectionIsNotVacuous() {
        assertThat(PRODUCTION_CLASSES.that(ArchitectureRules.CONTROLLERS))
                .extracting(JavaClass::getSimpleName)
                .contains("HealthController", "ProblemErrorController");
    }

    @Test
    @DisplayName("controllers do not depend on JPA, repositories or entities")
    void controllersDoNotUsePersistence() {
        ArchitectureRules.CONTROLLERS_DO_NOT_USE_PERSISTENCE.check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("no entity lives in a web package")
    void noEntitiesInWebPackages() {
        ArchitectureRules.NO_ENTITIES_IN_WEB_PACKAGES.check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("dependencies are injected through constructors, never into fields")
    void noFieldInjection() {
        ArchitectureRules.NO_FIELD_INJECTION.check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("the current time is read only through the Clock bean")
    void timeComesFromTheClock() {
        ArchitectureRules.TIME_COMES_FROM_THE_CLOCK.check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("nothing writes to standard output or standard error")
    void noStandardStreams() {
        ArchitectureRules.NO_STANDARD_STREAMS.check(PRODUCTION_CLASSES);
    }
}
