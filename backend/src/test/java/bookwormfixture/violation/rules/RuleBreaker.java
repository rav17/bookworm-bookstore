package bookwormfixture.violation.rules;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;

/** Breaks the field-injection, clock and standard-stream rules on purpose; used only by {@code GuardMetaTest}. */
public class RuleBreaker {

    @Autowired
    private Clock clock;

    long millis() {
        return System.currentTimeMillis();
    }

    Instant instant() {
        return Instant.now();
    }

    LocalDateTime localDateTime() {
        return LocalDateTime.now();
    }

    void printToStandardOut() {
        System.out.println(clock);
    }

    void printWithIo() {
        IO.println(clock);
    }
}
