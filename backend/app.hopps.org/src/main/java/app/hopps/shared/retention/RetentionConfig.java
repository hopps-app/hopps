package app.hopps.shared.retention;

import io.smallrye.config.ConfigMapping;

import java.time.Duration;
import java.util.Optional;

/**
 * How long the org service keeps personal data before {@link RetentionJob} deletes it. Each period is a duration in the
 * Quarkus format ({@code 90d}, {@code 365d}) and an environment variable:
 *
 * <pre>
 * HOPPS_RETENTION_MEMBER_ACTIVITY  = 90d
 * HOPPS_RETENTION_ADMIN_ACCESS_LOG = 365d
 * HOPPS_RETENTION_FAILED_BANK_IMPORT_FILES = 30d
 * HOPPS_RETENTION_INVITATIONS = 30d
 * </pre>
 *
 * A period that is not set or empty switches its deletion off: the data is kept. The recommended values are in
 * {@code infrastructure/hopps-app/.env.example} and the Helm chart's {@code values.yaml}.
 * {@link RetentionStartupValidator} checks the periods at startup.
 */
@ConfigMapping(prefix = "hopps.retention")
public interface RetentionConfig {

    /**
     * @return how long the daily activity of members behind the admin activity chart ({@code member_activity_day}) is
     *         kept; empty to keep it
     */
    Optional<Duration> memberActivity();

    /**
     * @return how long the impersonation log ({@code impersonation_audit}) and the support access log
     *         ({@code support_access_audit}) are kept, see ADR 0001 in {@code architecture/hopps/adr}; empty to keep
     *         them
     */
    Optional<Duration> adminAccessLog();

    /**
     * @return how long the uploaded file of a failed bank import is kept after the import finished; empty to keep it.
     *         The import record stays.
     */
    Optional<Duration> failedBankImportFiles();

    /**
     * @return how long an invitation into an organization stays pending after it was sent; empty to keep invitations
     *         pending. An older one is deleted, with the person if it was all they had in hopps, and with the identity
     *         provider account hopps created for them if it was never used.
     */
    Optional<Duration> invitations();
}
