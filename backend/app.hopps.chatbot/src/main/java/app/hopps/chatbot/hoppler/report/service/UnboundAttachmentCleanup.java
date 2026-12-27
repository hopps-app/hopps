package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.shared.storage.FileStorage;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Deletes screenshots that were uploaded but never taken by a report: the person left, removed the image or never sent
 * the report. The file goes first; if that fails, the row stays and the next run tries again.
 */
@ApplicationScoped
public class UnboundAttachmentCleanup {

    private static final Logger LOG = Logger.getLogger(UnboundAttachmentCleanup.class);

    private final ReportAttachmentRepository attachments;
    private final FileStorage storage;
    private final Duration maxAge;
    private final Clock clock = Clock.systemUTC();

    public UnboundAttachmentCleanup(ReportAttachmentRepository attachments, FileStorage storage,
            @ConfigProperty(name = "hoppler.retention.unbound-attachments", defaultValue = "24h") Duration maxAge) {
        this.attachments = attachments;
        this.storage = storage;
        this.maxAge = maxAge;
    }

    @Scheduled(every = "1h", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        int deleted = deleteExpired(clock.instant());
        if (deleted > 0) {
            LOG.infof("Deleted %d screenshots that no report took", deleted);
        }
    }

    /** @return how many screenshots were deleted */
    @Transactional
    public int deleteExpired(Instant now) {
        int deleted = 0;
        for (var attachment : attachments.findUnboundBefore(now.minus(maxAge))) {
            try {
                storage.delete(attachment.getStorageKey());
            } catch (RuntimeException e) {
                LOG.warnf(e, "The screenshot %s could not be deleted, trying again next time", attachment.getId());
                continue;
            }
            attachments.delete(attachment);
            deleted++;
        }
        return deleted;
    }
}
