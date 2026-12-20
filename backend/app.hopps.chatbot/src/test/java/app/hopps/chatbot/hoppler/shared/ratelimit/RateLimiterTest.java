package app.hopps.chatbot.hoppler.shared.ratelimit;

import jakarta.ws.rs.ClientErrorException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RateLimiterTest {

    private static final Duration HOUR = Duration.ofHours(1);

    private final MutableClock clock = new MutableClock();
    private final RateLimiter limiter = new RateLimiter(clock);

    @Test
    void allowsUpToTheMaximumThenAnswers429() {
        for (int i = 0; i < 3; i++) {
            limiter.acquire("message-ip", "1.2.3.4", 3, HOUR);
        }

        var e = assertThrows(ClientErrorException.class, () -> limiter.acquire("message-ip", "1.2.3.4", 3, HOUR));
        assertEquals(429, e.getResponse().getStatus());
    }

    @Test
    void countsKeysAndBucketsSeparately() {
        limiter.acquire("message-ip", "1.2.3.4", 1, HOUR);

        assertDoesNotThrow(() -> limiter.acquire("message-ip", "5.6.7.8", 1, HOUR));
        assertDoesNotThrow(() -> limiter.acquire("report-ip", "1.2.3.4", 1, HOUR));
    }

    @Test
    void startsANewWindowOnceTheOldOneIsOver() {
        limiter.acquire("message-ip", "1.2.3.4", 1, HOUR);
        assertThrows(ClientErrorException.class, () -> limiter.acquire("message-ip", "1.2.3.4", 1, HOUR));

        clock.advance(HOUR);

        assertDoesNotThrow(() -> limiter.acquire("message-ip", "1.2.3.4", 1, HOUR));
    }

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-19T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
