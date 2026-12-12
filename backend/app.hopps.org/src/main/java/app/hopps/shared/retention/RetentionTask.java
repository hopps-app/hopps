package app.hopps.shared.retention;

import java.time.Instant;
import java.util.Optional;

/**
 * Deletes one kind of data once its retention period from {@link RetentionConfig} has passed. Each slice implements
 * this for its own data as an {@code @ApplicationScoped} bean; {@link RetentionJob} runs all of them once a day.
 */
public interface RetentionTask {

    /**
     * @return short name for the log, for example {@code member-activity}
     */
    String name();

    /**
     * Deletes the data that is older than the period at {@code now}.
     *
     * @return how many rows were deleted and the cutoff used; empty when the period is not set and nothing is deleted
     */
    Optional<RetentionResult> prune(Instant now);
}
