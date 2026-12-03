package com.bookworm.support;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

/**
 * Fails a database-backed test class when no container runtime is reachable.
 *
 * <p>It throws rather than aborting: JUnit reports an aborted class as skipped, which would let a
 * build that never touched PostgreSQL look green (FR-008).
 */
public final class ContainerRuntimeGuard implements BeforeAllCallback {

    private static final String MESSAGE =
            "No container runtime is reachable, so database-backed tests cannot run (they are failed, "
                    + "never skipped). Install Podman if it is missing, then run 'podman machine start' "
                    + "and re-run the build. Details: specs/001-platform-foundation/"
                    + "quickstart.md section 7 (Troubleshooting).";

    private final ContainerRuntimeProbe probe;

    /** Used by JUnit when the extension is registered with {@code @ExtendWith}. */
    public ContainerRuntimeGuard() {
        this(DockerClientFactory.instance()::isDockerAvailable);
    }

    ContainerRuntimeGuard(ContainerRuntimeProbe probe) {
        this.probe = probe;
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        boolean available;
        try {
            available = probe.isAvailable();
        } catch (RuntimeException e) {
            throw new IllegalStateException(MESSAGE, e);
        }
        if (!available) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
