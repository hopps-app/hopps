package app.hopps.organization.service.authentik;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.organization.service.IdentityProvisioningService;
import app.hopps.organization.service.InvitationResult;
import app.hopps.shared.tenancy.TenancyService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Provisions member accounts in an Authentik instead of hopps's own Keycloak. Used when
 * {@code app.hopps.org.auth.provider=authentik}, see
 * {@link app.hopps.organization.service.IdentityProvisioningServiceProducer}.
 * <p>
 * Behaves like the Keycloak implementation: registering an organization creates the founder's account, inviting a
 * person links their existing account or creates one if they have none yet. Whether people may register organizations
 * at all is not decided here but by the tenancy mode of the installation. hopps assigns no roles or groups in
 * Authentik; the only roles hopps checks ({@code admin}) matter on its own hosted deployment alone.
 * <p>
 * <b>Subject mode:</b> the {@code uuid} this service captures from Authentik is persisted as
 * {@link Member#getKeycloakId()} and must equal the OIDC {@code sub} claim a login later presents. That only holds if
 * the Authentik OAuth2/OIDC Provider used for login has its "Subject mode" set to "Based on the User's UUID". The
 * default ("hashed user ID") does not match and would leave every invited member unable to log in
 * ({@code SecurityUtils} would 404 looking them up).
 * <p>
 * <b>External accounts</b> ({@code app.hopps.org.auth.authentik.provisioning=external}, see {@link AuthentikSettings}):
 * hopps never creates or deletes an account. The registration with a password is closed, an invitation only links an
 * account it finds (with an API token that may view users) and otherwise waits for the person's first login, where
 * {@link AuthentikAccountLinker} links them by email. hopps sends the notice itself in either case.
 */
@Typed(AuthentikIdentityProvisioningService.class)
@ApplicationScoped
public class AuthentikIdentityProvisioningService implements IdentityProvisioningService {

    private static final Logger LOG = LoggerFactory.getLogger(AuthentikIdentityProvisioningService.class);

    @Inject
    @RestClient
    AuthentikApi api;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.email-stage-id")
    Optional<String> recoveryEmailStageId;

    // Same validity as Keycloak's invitation link.
    @ConfigProperty(name = "app.hopps.org.auth.invitation.lifespan-seconds")
    long invitationLifespanSeconds;

    @Inject
    TenancyService tenancyService;

    @Inject
    AuthentikSettings settings;

    /** Error code when an account would have to be created at an Authentik whose accounts hopps does not manage. */
    public static final String ACCOUNTS_MANAGED_EXTERNALLY = "ACCOUNTS_MANAGED_EXTERNALLY";

    /**
     * Creates the founder's account with the password they picked while registering the organization. Sets
     * {@code keycloakId} and {@code status} on the given member as a side effect.
     * <p>
     * An existing account for that email is never touched: registration is anonymous, so linking it or setting its
     * password would hand the account to whoever typed in the address. The request fails with 409 instead, like it does
     * with Keycloak. Someone who already has an account logs in and creates their organization from there.
     *
     * @throws ClientErrorException
     *             (409 Conflict) if Authentik already has an account for that email
     * @throws jakarta.ws.rs.ForbiddenException
     *             (403, code {@value #ACCOUNTS_MANAGED_EXTERNALLY}) if hopps does not manage the accounts: the founder
     *             then logs in with their existing account and creates the organization from there
     */
    @Override
    public void createOwner(Member user, String newPassword) {
        if (settings.isExternal()) {
            throw TenancyService.forbidden(ACCOUNTS_MANAGED_EXTERNALLY,
                    "Accounts are managed at the identity provider; log in and create the organization from there");
        }
        if (newPassword == null || newPassword.isEmpty()) {
            throw new IllegalArgumentException("New password cannot be null or empty");
        }
        if (findByEmail(user.getEmail()) != null) {
            throw new ClientErrorException(Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("conflictingFields", Set.of("email")))
                    .build());
        }

        AuthentikUser created = api.createUser(toUserRequest(user));
        try {
            api.setPassword(created.pk(), new AuthentikPasswordRequest(newPassword));
        } catch (RuntimeException e) {
            // Most commonly Authentik's password policy rejecting it. Without a password the account is of no use, and
            // leaving it behind would block the next attempt with a conflict.
            LOG.warn("Could not set the password of the new Authentik account for {}, removing the account again",
                    user.getEmail());
            deleteUser(created.uuid());
            throw e;
        }

        // Persist the stable Authentik user id (uuid) so the member is linked by id, not by the mutable email.
        user.setKeycloakId(created.uuid());
        // The founder picked their password in the registration form, so the account is usable immediately.
        user.setStatus(MemberStatus.ACTIVE);
    }

    /**
     * Gives a person access to hopps through their Authentik account. An existing account (the usual case, the partner
     * has already created one) is linked as is. If its person has logged in before, they keep logging in the way they
     * already do and Authentik sends nothing, so hopps tells them itself ({@link InvitationResult#noticeNeeded()}). An
     * account that was never used (an earlier invitation's, say) gets the recovery email in which the person sets their
     * password, as otherwise they could never log in. Without an existing account, one without credentials is created
     * and gets the same email. No password is ever chosen by, or passed through, hopps.
     * <p>
     * Without a mail server (no email stage configured, or sending failed) a new account's set-password link is set as
     * {@link Member#getSetupLink()} for the inviting admin to pass on, and only on an installation with a single
     * organization: with several, the link is not even made, so no usable token stays behind at Authentik. An existing
     * account never gets such a link, as it would let the inviting admin take it over.
     * <p>
     * Sets {@code keycloakId}, {@code status} and possibly {@code setupLink} on the given member as a side effect. The
     * status is {@link MemberStatus#INVITED}, or {@link MemberStatus#INVITATION_FAILED} if the email could not be sent.
     *
     * @param user
     *            the member to provision; its email becomes the Authentik username of a new account
     * @param roleName
     *            ignored: hopps does not assign roles in the partner's Authentik
     *
     * @return whether this call created the account (only an account we created ourselves may be removed again if
     *         persisting fails), and whether hopps has to tell the person itself
     */
    @Override
    public InvitationResult inviteMember(Member user, String roleName) {
        if (settings.isExternal()) {
            return linkExternalAccount(user);
        }
        AuthentikUser existing = findByEmail(user.getEmail());
        if (existing != null) {
            LOG.info("Authentik account {} already exists, linking it", existing.uuid());
            // Persist the stable Authentik user id (uuid) so the member is linked by id, not by the mutable email.
            user.setKeycloakId(existing.uuid());
            if (existing.lastLogin() != null) {
                user.setStatus(MemberStatus.INVITED);
                return InvitationResult.linkedWithoutEmail();
            }
            // Never used: without the email, its person has no way to set a password.
            boolean sent = sendInvitationEmail(existing.pk());
            user.setStatus(sent ? MemberStatus.INVITED : MemberStatus.INVITATION_FAILED);
            return InvitationResult.emailed(false);
        }

        AuthentikUser created = api.createUser(toUserRequest(user));
        user.setKeycloakId(created.uuid());
        if (sendInvitationEmail(created.pk())) {
            user.setStatus(MemberStatus.INVITED);
        } else {
            user.setStatus(MemberStatus.INVITATION_FAILED);
            if (tenancyService.isSingle()) {
                user.setSetupLink(createSetupLink(created.pk(), user.getEmail()));
            }
        }
        return InvitationResult.emailed(true);
    }

    /**
     * Invitation when the operator manages the accounts: links the account Authentik has for the email, if hopps may
     * look it up, and creates nothing. Without an account (yet), or without a token to look it up, the member stays
     * unlinked until the person's first login, when {@link AuthentikAccountLinker} links them by email. Either way
     * hopps tells the person itself; Authentik sends nothing.
     */
    private InvitationResult linkExternalAccount(Member user) {
        if (settings.hasApiToken()) {
            try {
                AuthentikUser existing = findByEmail(user.getEmail());
                if (existing != null) {
                    LOG.info("Authentik account {} exists, linking it", existing.uuid());
                    user.setKeycloakId(existing.uuid());
                } else {
                    LOG.info("No Authentik account for the invited person yet, linking on their first login");
                }
            } catch (RuntimeException e) {
                // Looking up is a convenience: the first login links the account just as well.
                LOG.warn("Could not look up the invited person at Authentik, linking on their first login", e);
            }
        }
        user.setStatus(MemberStatus.INVITED);
        return InvitationResult.linkedWithoutEmail();
    }

    /**
     * Deletes an Authentik user: to undo a registration that failed after the account was created, and when the person
     * behind it is deleted. Failures are logged, not thrown: when undoing a failed request the original error is the
     * interesting one, and a deleted person is gone from hopps either way.
     */
    @Override
    public void deleteUser(String identityId) {
        if (settings.isExternal()) {
            LOG.info("Keeping Authentik user {}: the accounts are managed in Authentik", identityId);
            return;
        }
        try {
            AuthentikUser found = findByUuid(identityId);
            if (found == null) {
                LOG.warn("Could not remove Authentik user {}: no longer found", identityId);
                return;
            }
            api.deleteUser(found.pk());
        } catch (Exception e) {
            LOG.warn("Could not remove Authentik user {}", identityId, e);
        }
    }

    /**
     * Deletes the Authentik user unless it has ever logged in. When the accounts are managed in Authentik, nothing is
     * deleted and the account counts as in use, so nobody tries again.
     */
    @Override
    public AccountDeletion deleteIfUnused(String identityId) {
        if (settings.isExternal()) {
            LOG.info("Keeping Authentik user {}: the accounts are managed in Authentik", identityId);
            return AccountDeletion.IN_USE;
        }
        try {
            AuthentikUser found = findByUuid(identityId);
            if (found == null) {
                return AccountDeletion.DELETED;
            }
            if (found.lastLogin() != null) {
                LOG.info("Keeping Authentik user {}: it has logged in before", identityId);
                return AccountDeletion.IN_USE;
            }
            api.deleteUser(found.pk());
            return AccountDeletion.DELETED;
        } catch (Exception e) {
            LOG.warn("Could not remove unused Authentik user {}", identityId, e);
            return AccountDeletion.FAILED;
        }
    }

    /**
     * Asks Authentik to email the recovery link. Returns false instead of throwing when that fails, most commonly
     * because the email stage id is missing or wrong, or its flow has no working email backend. The account exists at
     * this point, and failing the whole request would leave the member unpersisted while the Authentik user exists.
     */
    private boolean sendInvitationEmail(long userId) {
        if (recoveryEmailStageId.isEmpty()) {
            LOG.info("No email stage configured (app.hopps.org.auth.authentik.email-stage-id), not emailing user {}",
                    userId);
            return false;
        }
        try {
            String stageId = recoveryEmailStageId.get();
            api.sendRecoveryEmail(userId, stageId, new AuthentikRecoveryRequest(stageId, tokenDuration()));
            return true;
        } catch (Exception e) {
            LOG.warn("Could not send the invitation email to user {}. Is app.hopps.org.auth.authentik.email-stage-id a "
                    + "working email stage?", userId, e);
            return false;
        }
    }

    /**
     * Asks Authentik for the set-password link without mailing it. Returns null instead of throwing when that fails,
     * most commonly because the Authentik brand has no recovery flow; an admin then has to set a password in Authentik.
     * The link itself is never logged: it is a credential for the new account.
     */
    private String createSetupLink(long userId, String email) {
        try {
            return api.createRecoveryLink(userId, new AuthentikRecoveryRequest(null, tokenDuration())).link();
        } catch (Exception e) {
            LOG.warn("Could not create a set-password link for {}. Does the Authentik brand have a recovery flow, "
                    + "with Authentication set to 'No requirement'?", email, e);
            return null;
        }
    }

    private String tokenDuration() {
        return "seconds=" + invitationLifespanSeconds;
    }

    private AuthentikUser findByEmail(String email) {
        List<AuthentikUser> found = api.findUsersByEmail(email).results();
        return found.isEmpty() ? null : found.getFirst();
    }

    private AuthentikUser findByUuid(String uuid) {
        List<AuthentikUser> found = api.findUsersByUuid(uuid).results();
        return found.isEmpty() ? null : found.getFirst();
    }

    private static AuthentikUserRequest toUserRequest(Member user) {
        String name = (user.getFirstName() + " " + user.getLastName()).trim();
        return new AuthentikUserRequest(user.getEmail(), name, user.getEmail(), true);
    }
}
