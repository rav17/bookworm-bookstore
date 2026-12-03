package com.bookworm;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.TimeZone;
import org.junit.jupiter.api.Test;

class BookWormApplicationTest {

    @Test
    void configuresUtcTimezoneBeforeStartingSpring() {
        TimeZone originalTimezone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Calcutta"));

            BookWormApplication.configureUtcTimezone();

            assertThat(TimeZone.getDefault().getID()).isEqualTo("UTC");
        } finally {
            TimeZone.setDefault(originalTimezone);
        }
    }
}
