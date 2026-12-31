package app.hopps.shared.retention;

import java.time.Instant;

/**
 * Outcome of one {@link RetentionTask} run: the number of deleted rows and the cutoff; data before the cutoff was
 * deleted.
 */
public record RetentionResult(long deleted, Instant cutoff) {
}
