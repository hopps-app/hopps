package app.hopps.shared.tenancy;

import app.hopps.organization.repository.OrganizationRepository;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Refuses to start a single-tenant installation on a database that holds more than one organization. That state can
 * only come from pointing a multi-tenant database at {@code HOPPS_TENANCY_MODE=single}, and silently picking one of the
 * organizations as "the" one would be worse than a clear failure.
 * <p>
 * Also refuses a setup owner email ({@code HOPPS_SETUP_OWNER_EMAIL}) outside single-tenant mode, where there is no
 * initial setup it could restrict, and one that is not an email address.
 * </p>
 */
@ApplicationScoped
public class TenancyStartupValidator {

    private static final Logger LOG = LoggerFactory.getLogger(TenancyStartupValidator.class);

    @Inject
    TenancyConfig config;

    @Inject
    OrganizationRepository organizationRepository;

    @ConfigProperty(name = "hopps.setup.owner-email")
    Optional<String> setupOwnerEmail;

    void onStart(@Observes StartupEvent event) {
        long organizations = organizationRepository.count();
        validate(config.mode(), organizations);
        validateSetupOwner(config.mode(), setupOwnerEmail);
        LOG.info("Tenancy mode: {} ({} active organization(s))", config.mode(), organizations);
    }

    /**
     * @throws IllegalStateException
     *             when the mode is {@link TenancyConfig.Mode#SINGLE} and the database holds more than one active
     *             organization
     */
    static void validate(TenancyConfig.Mode mode, long activeOrganizations) {
        if (mode == TenancyConfig.Mode.SINGLE && activeOrganizations > 1) {
            throw new IllegalStateException("HOPPS_TENANCY_MODE=single, but the database holds " + activeOrganizations
                    + " active organizations. A single-tenant installation must have at most one. Either switch back to"
                    + " HOPPS_TENANCY_MODE=multi or remove the surplus organizations first.");
        }
    }

    /**
     * @throws IllegalStateException
     *             when a setup owner email is configured outside {@link TenancyConfig.Mode#SINGLE}, or is not an email
     *             address
     */
    static void validateSetupOwner(TenancyConfig.Mode mode, Optional<String> setupOwnerEmail) {
        if (setupOwnerEmail.isEmpty()) {
            return;
        }
        if (mode != TenancyConfig.Mode.SINGLE) {
            throw new IllegalStateException("HOPPS_SETUP_OWNER_EMAIL is set, but HOPPS_TENANCY_MODE is not single. The"
                    + " setup owner only applies to a single-tenant installation; remove the variable or switch to"
                    + " HOPPS_TENANCY_MODE=single.");
        }
        String email = setupOwnerEmail.get().strip();
        int at = email.indexOf('@');
        if (at <= 0 || at != email.lastIndexOf('@') || at == email.length() - 1 || email.contains(" ")) {
            throw new IllegalStateException(
                    "HOPPS_SETUP_OWNER_EMAIL is not an email address: '" + setupOwnerEmail.get() + "'");
        }
    }
}
