package app.hopps.shared.retention;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RetentionJobTest {

    private static final Instant NOW = Instant.parse("2026-12-12T03:15:00Z");

    @Test
    @DisplayName("runs every task with the same time, also those whose period is not set")
    void runsAllTasks() {
        List<Instant> calls = new ArrayList<>();
        RetentionTask notSet = new RetentionTask() {
            @Override
            public String name() {
                return "not-set";
            }

            @Override
            public Optional<RetentionResult> prune(Instant now) {
                calls.add(now);
                return Optional.empty();
            }
        };

        int failed = RetentionJob.run(NOW, List.of(task("a", calls), notSet, task("b", calls)));

        assertEquals(0, failed);
        assertEquals(List.of(NOW, NOW, NOW), calls);
    }

    @Test
    @DisplayName("keeps running the other tasks when one fails")
    void continuesAfterFailure() {
        List<Instant> calls = new ArrayList<>();
        RetentionTask failing = new RetentionTask() {
            @Override
            public String name() {
                return "failing";
            }

            @Override
            public Optional<RetentionResult> prune(Instant now) {
                throw new IllegalStateException("storage unavailable");
            }
        };

        int failed = RetentionJob.run(NOW, List.of(failing, task("b", calls)));

        assertEquals(1, failed);
        assertEquals(List.of(NOW), calls);
    }

    private static RetentionTask task(String name, List<Instant> calls) {
        return new RetentionTask() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public Optional<RetentionResult> prune(Instant now) {
                calls.add(now);
                return Optional.of(new RetentionResult(0, now));
            }
        };
    }
}
