package com.bookworm.platform.health;

import com.bookworm.platform.config.AppProperties;
import com.bookworm.platform.error.ServiceUnavailableException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Reports whether the platform can serve requests. The database answer is reused for
 * {@code app.health.cache-ttl}, so a burst of callers costs one probe rather than one each.
 */
@Service
public final class HealthService {

    private final DatabaseProbe probe;
    private final Clock clock;
    private final Duration cacheTtl;
    private final Object refreshLock = new Object();

    private volatile Result latest;

    public HealthService(DatabaseProbe probe, Clock clock, AppProperties properties) {
        this.probe = probe;
        this.clock = clock;
        this.cacheTtl = properties.health().cacheTtl();
    }

    /** Returns normally when ready; throws {@link ServiceUnavailableException} when it is not. */
    public void requireReady() {
        if (!current().reachable()) {
            throw new ServiceUnavailableException();
        }
    }

    private Result current() {
        Result seen = latest;
        if (isFresh(seen)) {
            return seen;
        }
        synchronized (refreshLock) {
            seen = latest;
            if (isFresh(seen)) {
                return seen;
            }
            boolean reachable = probe.isReachable();
            Result fresh = new Result(clock.instant(), reachable);
            latest = fresh;
            return fresh;
        }
    }

    // A clock that steps backwards makes the age negative; treat that as stale rather than fresh.
    private boolean isFresh(Result result) {
        if (result == null) {
            return false;
        }
        Duration age = Duration.between(result.checkedAt(), clock.instant());
        return !age.isNegative() && age.compareTo(cacheTtl) < 0;
    }

    private record Result(Instant checkedAt, boolean reachable) {}
}
