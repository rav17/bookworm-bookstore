package com.bookworm.support;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base class for tests that need PostgreSQL. Each subclass gets its own empty database, which is
 * dropped when the class finishes (FR-008). Fails, rather than skips, when no container runtime is
 * available.
 *
 * <p>The Spring context is closed after each class because a cached context would keep pointing at
 * the previous class's dropped database. Test classes run one at a time, so the current database is
 * held in a single static reference; do not enable parallel class execution without changing that.
 */
@ExtendWith({ContainerRuntimeGuard.class, DatabaseBackedTest.FreshDatabase.class})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class DatabaseBackedTest {

    private static final AtomicReference<TestDatabases.Database> CURRENT = new AtomicReference<>();

    // application.yml defaults the Flyway credentials to env placeholders, so they are set here too.
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> database().jdbcUrl());
        registry.add("spring.datasource.username", () -> database().username());
        registry.add("spring.datasource.password", () -> database().password());
        registry.add("spring.flyway.user", () -> database().username());
        registry.add("spring.flyway.password", () -> database().password());
    }

    protected static TestDatabases.Database database() {
        TestDatabases.Database current = CURRENT.get();
        if (current == null) {
            throw new IllegalStateException("No test database is open for this class");
        }
        return current;
    }

    static final class FreshDatabase implements BeforeAllCallback, AfterAllCallback {

        @Override
        public void beforeAll(ExtensionContext context) {
            CURRENT.set(TestDatabases.createFreshDatabase());
        }

        @Override
        public void afterAll(ExtensionContext context) {
            TestDatabases.Database finished = CURRENT.getAndSet(null);
            if (finished != null) {
                TestDatabases.drop(finished.name());
            }
        }
    }
}
