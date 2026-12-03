package com.bookworm.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.opentest4j.TestAbortedException;

class ContainerRuntimeGuardTest {

    private final ExtensionContext context = mock(ExtensionContext.class);

    @Test
    @DisplayName("a missing container runtime fails the class")
    void absentRuntimeFails() {
        ContainerRuntimeGuard guard = new ContainerRuntimeGuard(() -> false);

        assertThatThrownBy(() -> guard.beforeAll(context)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("a missing container runtime is never reported as a skipped test")
    void absentRuntimeIsNotASkip() {
        ContainerRuntimeGuard guard = new ContainerRuntimeGuard(() -> false);

        // JUnit reports a TestAbortedException (the type behind assumptions) as skipped, not failed.
        assertThatThrownBy(() -> guard.beforeAll(context)).isNotInstanceOf(TestAbortedException.class);
    }

    @Test
    @DisplayName("a probe that itself fails is also a failure; the cause is kept but its text is not echoed")
    void failingProbeFails() {
        IllegalArgumentException boom = new IllegalArgumentException("socket error");
        ContainerRuntimeGuard guard = new ContainerRuntimeGuard(() -> {
            throw boom;
        });

        Throwable thrown = catchThrowable(() -> guard.beforeAll(context));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).isNotInstanceOf(TestAbortedException.class);
        assertThat(thrown).hasCause(boom);
        assertThat(thrown.getMessage()).doesNotContain("socket error");
    }

    @Test
    @DisplayName("a present container runtime lets the class run")
    void presentRuntimePasses() {
        ContainerRuntimeGuard guard = new ContainerRuntimeGuard(() -> true);

        assertThatCode(() -> guard.beforeAll(context)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the failure message names the missing runtime, the runbook section and the remedy")
    void messageIsActionable() {
        ContainerRuntimeGuard guard = new ContainerRuntimeGuard(() -> false);

        assertThatThrownBy(() -> guard.beforeAll(context))
                .hasMessageContaining("container runtime")
                .hasMessageContaining("Podman")
                .hasMessageContaining("quickstart.md section 7 (Troubleshooting)")
                .hasMessageContaining("podman machine start");
    }

    @Test
    @DisplayName("a probe that itself fails gets the same actionable message")
    void failingProbeMessageIsActionable() {
        ContainerRuntimeGuard guard = new ContainerRuntimeGuard(() -> {
            throw new IllegalArgumentException("socket error");
        });

        assertThatThrownBy(() -> guard.beforeAll(context))
                .hasMessageContaining("quickstart.md section 7 (Troubleshooting)")
                .hasMessageContaining("podman machine start");
    }

    @Test
    @DisplayName("the runbook section the message cites exists")
    void citedRunbookSectionExists() throws IOException {
        String quickstart = Files.readString(Path.of("..", "specs", "001-platform-foundation", "quickstart.md"));

        assertThat(quickstart).contains("## 7. Troubleshooting");
    }
}
