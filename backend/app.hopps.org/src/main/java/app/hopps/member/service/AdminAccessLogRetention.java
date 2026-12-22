package app.hopps.member.service;

import app.hopps.member.domain.ImpersonationAudit;
import app.hopps.member.domain.SupportAccessAudit;
import app.hopps.shared.retention.RetentionConfig;
import app.hopps.shared.retention.RetentionResult;
import app.hopps.shared.retention.RetentionTask;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Deletes rows of the impersonation log ({@link ImpersonationAudit}) and the support access log
 * ({@link SupportAccessAudit}) older than {@link RetentionConfig#adminAccessLog()}, see ADR 0001 in
 * {@code architecture/hopps/adr}.
 */
@ApplicationScoped
public class AdminAccessLogRetention implements RetentionTask {

    @Inject
    RetentionConfig retentionConfig;

    @Override
    public String name() {
        return "admin-access-log";
    }

    @Override
    @Transactional
    public Optional<RetentionResult> prune(Instant now) {
        return retentionConfig.adminAccessLog().map(period -> {
            Instant cutoff = now.minus(period);
            long deleted = ImpersonationAudit.delete("createdAt < ?1", cutoff)
                    + SupportAccessAudit.delete("createdAt < ?1", cutoff);
            return new RetentionResult(deleted, cutoff);
        });
    }
}
