package app.hopps.report.service;

import app.hopps.report.repository.ReportRepository;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Deletes the reports the team finished a year ago (the period is a setting) with their screenshots and history. Open
 * reports stay. One report at a time: its screenshots go first, and a report that fails stays for the next run.
 */
@ApplicationScoped
public class ReportRetentionJob {

    private static final Logger LOG = Logger.getLogger(ReportRetentionJob.class);
    private static final int BATCH = 200;

    private final ReportRepository reports;
    private final AdminReportService service;
    private final Duration afterDone;
    private final Clock clock = Clock.systemUTC();

    public ReportRetentionJob(ReportRepository reports, AdminReportService service,
            @ConfigProperty(name = "hopps.report.retention.after-done", defaultValue = "365d") Duration afterDone) {
        this.reports = reports;
        this.service = service;
        this.afterDone = afterDone;
    }

    @Scheduled(cron = "{hopps.report.retention.cron:0 30 3 * * ?}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        int deleted = deleteExpired(clock.instant());
        if (deleted > 0) {
            LOG.infof("Retention: deleted %d reports", deleted);
        }
    }

    /** @return how many reports were deleted */
    public int deleteExpired(Instant now) {
        int deleted = 0;
        List<UUID> expired = reports.findExpiredIds(now.minus(afterDone), BATCH);
        for (UUID id : expired) {
            try {
                service.delete(id, "retention");
                deleted++;
            } catch (RuntimeException e) {
                LOG.warnf(e, "The report %s could not be deleted, trying again next time", id);
            }
        }
        return deleted;
    }
}
