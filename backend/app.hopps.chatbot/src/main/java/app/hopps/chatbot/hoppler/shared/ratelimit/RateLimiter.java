package app.hopps.chatbot.hoppler.shared.ratelimit;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits how often one client (an IP or a user) may do something in a time window. In memory and per instance: it is a
 * brake against bots and runaway clients, not an exact quota.
 */
@ApplicationScoped
public class RateLimiter {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private record Window(Instant start, Duration length, int count) {
        boolean isOver(Instant now) {
            return !now.isBefore(start.plus(length));
        }
    }

    public RateLimiter() {
        this(Clock.systemUTC());
    }

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Counts one action of {@code key} in {@code bucket} (e.g. "message-ip" and the client IP).
     *
     * @throws ClientErrorException
     *             (429) if the key has used up {@code max} actions in the current window
     */
    public void acquire(String bucket, String key, int max, Duration window) {
        Instant now = clock.instant();
        Window current = windows.compute(bucket + "|" + key,
                (k, w) -> w == null || w.isOver(now) ? new Window(now, window, 1)
                        : new Window(w.start(), w.length(), w.count() + 1));
        if (current.count() > max) {
            throw new ClientErrorException("Too many requests, please try again later",
                    Response.Status.TOO_MANY_REQUESTS);
        }
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.entrySet().removeIf(e -> e.getValue().isOver(now));
        }
    }
}
