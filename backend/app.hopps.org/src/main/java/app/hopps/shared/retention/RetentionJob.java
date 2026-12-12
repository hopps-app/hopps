package app.hopps.shared.retention;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * Runs every {@link RetentionTask} once a day at night and logs, per task, how many rows it deleted and the cutoff. A
 * task whose period is not set deletes nothing. A task that fails is logged and the remaining tasks still run.
 */
@ApplicationScoped
public class RetentionJob {

    private static final Logger LOG = LoggerFactory.getLogger(RetentionJob.class);

    @Inject
    @Any
    Instance<RetentionTask> tasks;

    @Scheduled(cron = "0 15 3 * * ?")
    void run() {
        run(Instant.now(), tasks);
    }

    /**
     * @return the number of tasks that failed
     */
    static int run(Instant now, Iterable<RetentionTask> tasks) {
        int failed = 0;
        for (RetentionTask task : tasks) {
            try {
                task.prune(now)
                        .ifPresentOrElse(
                                result -> LOG.info("Retention {}: deleted {} rows created before {}", task.name(),
                                        result.deleted(), result.cutoff()),
                                () -> LOG.debug("Retention {}: period not set, nothing deleted", task.name()));
            } catch (RuntimeException e) {
                failed++;
                LOG.error("Retention {} failed", task.name(), e);
            }
        }
        return failed;
    }
}
