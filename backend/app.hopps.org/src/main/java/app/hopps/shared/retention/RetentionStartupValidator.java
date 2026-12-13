package app.hopps.shared.retention;

import app.hopps.organization.api.AdminDashboardResource;
import app.hopps.organization.repository.AdminOrganizationRepository;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Optional;

/**
 * Refuses to start with a retention period that would delete data still in use: every set period must be at least one
 * day, and the member activity period must cover the admin activity charts. Logs each period, or that its data is kept.
 * <p>
 * A number without unit is read as seconds, so {@code HOPPS_RETENTION_ADMIN_ACCESS_LOG=365} is refused here.
 * </p>
 */
@ApplicationScoped
public class RetentionStartupValidator {

    private static final Logger LOG = LoggerFactory.getLogger(RetentionStartupValidator.class);

    static final Duration MINIMUM = Duration.ofDays(1);

    /** Longest window an admin activity chart reads from {@code member_activity_day}. */
    static final int ACTIVITY_CHART_DAYS = Math.max(AdminDashboardResource.ACTIVITY_WINDOW_DAYS,
            AdminOrganizationRepository.ACTIVITY_WINDOW_DAYS);

    @Inject
    RetentionConfig config;

    void onStart(@Observes StartupEvent event) {
        validate(config);
        LOG.info("Retention: member activity {}, admin access log {}, failed bank import files {}, invitations {}",
                describe(config.memberActivity()), describe(config.adminAccessLog()),
                describe(config.failedBankImportFiles()), describe(config.invitations()));
    }

    /**
     * @throws IllegalStateException
     *             when a set period is shorter than one day, or the member activity period is shorter than the admin
     *             activity charts
     */
    static void validate(RetentionConfig config) {
        config.memberActivity().ifPresent(period -> {
            requireAtLeastOneDay("HOPPS_RETENTION_MEMBER_ACTIVITY", period);
            if (period.toDays() < ACTIVITY_CHART_DAYS) {
                throw new IllegalStateException("HOPPS_RETENTION_MEMBER_ACTIVITY is " + period.toDays()
                        + " days, but the admin activity charts show the last " + ACTIVITY_CHART_DAYS
                        + " days. Set at least " + ACTIVITY_CHART_DAYS + "d.");
            }
        });
        config.adminAccessLog().ifPresent(period -> requireAtLeastOneDay("HOPPS_RETENTION_ADMIN_ACCESS_LOG", period));
        config.failedBankImportFiles()
                .ifPresent(period -> requireAtLeastOneDay("HOPPS_RETENTION_FAILED_BANK_IMPORT_FILES", period));
        config.invitations().ifPresent(period -> requireAtLeastOneDay("HOPPS_RETENTION_INVITATIONS", period));
    }

    private static void requireAtLeastOneDay(String variable, Duration period) {
        if (period.compareTo(MINIMUM) < 0) {
            throw new IllegalStateException(variable + " is " + period + ", shorter than one day. Write the period"
                    + " with a unit, for example 90d; a number without unit is read as seconds.");
        }
    }

    private static String describe(Optional<Duration> period) {
        return period.map(p -> p.toDays() + " days").orElse("kept forever (not set)");
    }
}
