package com.bookworm.platform.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.platform.config.AppProperties;
import com.bookworm.platform.error.ServiceUnavailableException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HealthServiceTest {

    private static final Duration TTL = Duration.ofSeconds(2);

    private final DatabaseProbe probe = mock(DatabaseProbe.class);
    private final MutableClock clock = new MutableClock();
    private final HealthService service = new HealthService(probe, clock, properties(TTL));

    @Test
    @DisplayName("a reachable database is ready")
    void reachableIsReady() {
        when(probe.isReachable()).thenReturn(true);

        assertThatCode(service::requireReady).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("an unreachable database is not ready, with the standard service-unavailable error")
    void unreachableIsNotReady() {
        when(probe.isReachable()).thenReturn(false);

        assertThatThrownBy(service::requireReady)
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("Service unavailable");
    }

    @Test
    @DisplayName("within the TTL the last result is reused without probing again")
    void resultIsReusedWithinTtl() {
        when(probe.isReachable()).thenReturn(true);

        service.requireReady();
        clock.advance(TTL.minusNanos(1));
        service.requireReady();

        verify(probe, times(1)).isReachable();
    }

    @Test
    @DisplayName("one thousand calls within a TTL reuse one database probe")
    void thousandCallsWithinTtlShareOneProbe() {
        when(probe.isReachable()).thenReturn(true);
        HealthService wallClockService = new HealthService(probe, Clock.systemUTC(), properties(TTL));

        long started = System.nanoTime();
        for (int i = 0; i < 1_000; i++) {
            wallClockService.requireReady();
        }
        long elapsed = System.nanoTime() - started;

        assertThat(elapsed).as("1,000 calls complete within one 2-second TTL").isLessThan(TTL.toNanos());
        verify(probe, times(1)).isReachable();
    }

    @Test
    @DisplayName("once the TTL has elapsed the database is probed again")
    void resultExpiresAtTtl() {
        when(probe.isReachable()).thenReturn(true);

        service.requireReady();
        clock.advance(TTL);
        service.requireReady();

        verify(probe, times(2)).isReachable();
    }

    @Test
    @DisplayName("a failure is also cached for the TTL")
    void failureIsCachedWithinTtl() {
        when(probe.isReachable()).thenReturn(false);

        assertThatThrownBy(service::requireReady).isInstanceOf(ServiceUnavailableException.class);
        clock.advance(TTL.minusNanos(1));
        assertThatThrownBy(service::requireReady).isInstanceOf(ServiceUnavailableException.class);

        verify(probe, times(1)).isReachable();
    }

    @Test
    @DisplayName("ready turns not-ready when a later probe fails")
    void readyBecomesNotReady() {
        when(probe.isReachable()).thenReturn(true, false);

        service.requireReady();
        clock.advance(TTL);

        assertThatThrownBy(service::requireReady).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    @DisplayName("not-ready recovers on the first successful probe after the TTL, with no restart")
    void notReadyRecovers() {
        when(probe.isReachable()).thenReturn(false, true);

        assertThatThrownBy(service::requireReady).isInstanceOf(ServiceUnavailableException.class);
        clock.advance(TTL);

        assertThatCode(service::requireReady).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a clock that steps backwards does not keep an old result alive")
    void backwardsClockForcesAProbe() {
        when(probe.isReachable()).thenReturn(true);

        service.requireReady();
        clock.advance(Duration.ofSeconds(-30));
        service.requireReady();

        verify(probe, times(2)).isReachable();
    }

    @Test
    @DisplayName("50 simultaneous callers within one TTL cause a single probe")
    void concurrentCallersShareOneProbe() throws Exception {
        int callers = 50;
        AtomicInteger arrived = new AtomicInteger();
        when(probe.isReachable()).thenAnswer(invocation -> {
            // Hold the first probe open until every caller has reached the service.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (arrived.get() < callers && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            return true;
        });

        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < callers; i++) {
                results.add(pool.submit(() -> {
                    go.await();
                    arrived.incrementAndGet();
                    service.requireReady();
                    return null;
                }));
            }
            go.countDown();
            for (Future<?> result : results) {
                result.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        verify(probe, times(1)).isReachable();
    }

    @Test
    @DisplayName("the TTL comes from the configured app.health.cache-ttl")
    void ttlIsConfigurable() {
        HealthService longer = new HealthService(probe, clock, properties(Duration.ofSeconds(10)));
        when(probe.isReachable()).thenReturn(true);

        longer.requireReady();
        clock.advance(Duration.ofSeconds(9));
        longer.requireReady();

        verify(probe, times(1)).isReachable();
    }

    private static AppProperties properties(Duration ttl) {
        return new AppProperties(
                new AppProperties.Cors(List.of()), new AppProperties.Http(1_048_576), new AppProperties.Health(ttl));
    }

    private static final class MutableClock extends Clock {

        private volatile Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration amount) {
            now = now.plus(amount);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
