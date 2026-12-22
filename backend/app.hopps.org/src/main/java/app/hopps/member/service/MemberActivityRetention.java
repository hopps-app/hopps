package app.hopps.member.service;

import app.hopps.member.repository.MemberActivityRepository;
import app.hopps.shared.retention.RetentionConfig;
import app.hopps.shared.retention.RetentionResult;
import app.hopps.shared.retention.RetentionTask;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Deletes rows of {@code member_activity_day} older than {@link RetentionConfig#memberActivity()}. Keeps the current
 * day and the days before it within the period.
 */
@ApplicationScoped
public class MemberActivityRetention implements RetentionTask {

    @Inject
    MemberActivityRepository activityRepository;

    @Inject
    RetentionConfig retentionConfig;

    @Override
    public String name() {
        return "member-activity";
    }

    @Override
    public Optional<RetentionResult> prune(Instant now) {
        return retentionConfig.memberActivity().map(period -> {
            ZoneId zone = ZoneId.systemDefault();
            LocalDate cutoff = LocalDate.ofInstant(now, zone).minusDays(period.toDays() - 1L);
            int deleted = activityRepository.pruneOlderThan(cutoff);
            return new RetentionResult(deleted, cutoff.atStartOfDay(zone).toInstant());
        });
    }
}
