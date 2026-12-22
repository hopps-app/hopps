package app.hopps.shared.tenancy;

import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.authentik.AuthentikSettings;
import app.hopps.shared.domain.EmailAddress;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Map;
import java.util.Optional;

/**
 * Answers the questions the rest of the application has about the tenancy mode: are we single-tenant, has the one
 * organization been set up yet, and which one is it. Nothing here is cached on purpose — the organization count only
 * changes during the initial setup, and the name can be edited any time, so every answer is read fresh.
 */
@ApplicationScoped
public class TenancyService {

    /** Error code sent when sign-up is attempted after the single organization has already been set up. */
    public static final String SETUP_COMPLETE = "SETUP_COMPLETE";

    /** Error code sent when someone other than the configured setup owner attempts the initial setup. */
    public static final String SETUP_NOT_ALLOWED = "SETUP_NOT_ALLOWED";

    @Inject
    TenancyConfig config;

    /**
     * Email address of the account that alone may do the initial setup of a single-tenant installation. Empty: anyone
     * may do it, by signing up or with an account the identity provider already knows.
     */
    @ConfigProperty(name = "hopps.setup.owner-email")
    Optional<String> setupOwnerEmail;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    AuthentikSettings authentikSettings;

    public TenancyConfig.Mode mode() {
        return config.mode();
    }

    public boolean isSingle() {
        return config.mode() == TenancyConfig.Mode.SINGLE;
    }

    /**
     * Whether the initial setup still has to happen: single-tenant mode and no (active) organization yet. In
     * multi-tenant mode there is no such thing as a setup, so this is always false.
     */
    public boolean isSetupRequired() {
        return isSingle() && organizationRepository.count() == 0;
    }

    /**
     * Whether the anonymous sign-up is closed for the initial setup, which then happens with an account the identity
     * provider knows already: because it is reserved for the configured setup owner, or because hopps does not manage
     * the accounts (Authentik with {@code provisioning=external}) and so cannot create the owner's. Only relevant in
     * single-tenant mode.
     */
    public boolean isSetupRestricted() {
        return isSingle() && (setupOwnerEmail().isPresent() || authentikSettings.isExternal());
    }

    /**
     * Whether the account with this email may do the initial setup now: the setup is pending, and either nobody is
     * configured as its owner or the email is the configured one (compared case-insensitively).
     */
    public boolean isSetupAllowedFor(String email) {
        if (!isSetupRequired()) {
            return false;
        }
        return setupOwnerEmail().map(owner -> owner.equals(EmailAddress.normalize(email))).orElse(true);
    }

    /**
     * Guards the anonymous sign-up, which creates the owner's account along with the organization: on a single-tenant
     * installation with a configured setup owner it is closed, because the email is not confirmed at that point and
     * anyone could register with the owner's address. The owner logs in with their existing account instead.
     *
     * @throws ForbiddenException
     *             with code {@link #SETUP_COMPLETE} when the single organization has already been created, or
     *             {@link #SETUP_NOT_ALLOWED} when the setup is reserved for the configured owner
     */
    public void assertAnonymousSignUpAllowed() {
        assertSignUpAllowed();
        if (isSetupRestricted()) {
            throw forbidden(SETUP_NOT_ALLOWED, "The initial setup is reserved for the configured owner account");
        }
    }

    /**
     * Guards creating an organization for a logged-in account.
     *
     * @throws ForbiddenException
     *             with code {@link #SETUP_COMPLETE} when the single organization has already been created, or
     *             {@link #SETUP_NOT_ALLOWED} when the setup is reserved for an owner with a different email
     */
    public void assertSignUpAllowedFor(String email) {
        assertSignUpAllowed();
        if (isSetupRestricted() && !isSetupAllowedFor(email)) {
            throw forbidden(SETUP_NOT_ALLOWED, "The initial setup is reserved for the configured owner account");
        }
    }

    /** The configured setup owner's email, normalized; empty when none is set. */
    Optional<String> setupOwnerEmail() {
        return setupOwnerEmail.map(EmailAddress::normalize);
    }

    /**
     * The one organization of a single-tenant installation, once it exists. Empty in multi-tenant mode and before the
     * initial setup.
     */
    public Optional<Organization> singleOrganization() {
        if (!isSingle()) {
            return Optional.empty();
        }
        return Optional.ofNullable(organizationRepository.findAll().firstResult());
    }

    /**
     * Guards creating an organization, both the anonymous sign-up and the one for an account that already exists: in
     * single-tenant mode either is only open until the organization exists.
     *
     * @throws ForbiddenException
     *             with code {@link #SETUP_COMPLETE} when the single organization has already been created
     */
    public void assertSignUpAllowed() {
        if (isSingle() && !isSetupRequired()) {
            throw forbidden(SETUP_COMPLETE, "This installation already has its organization; sign-up is closed");
        }
    }

    public static ForbiddenException forbidden(String code, String message) {
        return new ForbiddenException(Response.status(Response.Status.FORBIDDEN)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("code", code, "message", message))
                .build());
    }
}
