package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Used when {@code app.hopps.org.auth.provider=keycloak}, the default. See {@link IdentityProvisioningServiceProducer}.
 */
@Typed(KeycloakIdentityProvisioningService.class)
@ApplicationScoped
public class KeycloakIdentityProvisioningService implements IdentityProvisioningService {

    private static final Logger LOG = LoggerFactory.getLogger(KeycloakIdentityProvisioningService.class);

    private static final String UPDATE_PASSWORD_ACTION = "UPDATE_PASSWORD";
    private static final String VERIFY_EMAIL_ACTION = "VERIFY_EMAIL";

    @Inject
    Keycloak keycloak;

    @ConfigProperty(name = "app.hopps.org.auth.realm-name")
    String realmName;

    @ConfigProperty(name = "app.hopps.org.auth.default-role")
    String ownerRoleName;

    @ConfigProperty(name = "app.hopps.org.auth.invitation.client-id")
    String invitationClientId;

    @ConfigProperty(name = "app.hopps.org.auth.invitation.redirect-uri")
    String invitationRedirectUri;

    @ConfigProperty(name = "app.hopps.org.auth.invitation.lifespan-seconds")
    int invitationLifespanSeconds;

    @Override
    public void createOwner(Member user, String newPassword) {

        if (newPassword == null || newPassword.isEmpty()) {
            throw new IllegalArgumentException("New password cannot be null or empty");
        }

        RealmResource realmResource = keycloak.realm(realmName);
        UsersResource usersResource = realmResource.users();
        RoleRepresentation ownerRole = ensureRealmRole(realmResource, ownerRoleName);

        UserRepresentation userRepresentation = getUserRepresentation(user, newPassword);
        Response response = usersResource.create(userRepresentation);

        if (response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
            String body = response.readEntity(String.class);
            throw new WebApplicationException("Could not create user, body: " + body, response);
        }

        response.close();

        // Assign a user to the owner role
        UserRepresentation createdUser = usersResource.search(userRepresentation.getUsername())
                .getFirst();

        // Persist the stable Keycloak user id (sub) on the member so it can be linked by id, not by the mutable email.
        user.setKeycloakId(createdUser.getId());
        // The founder picked their password in the registration form, so the account is usable immediately.
        user.setStatus(MemberStatus.ACTIVE);

        usersResource.get(createdUser.getId())
                .roles()
                .realmLevel()
                .add(List.of(ownerRole));
    }

    /**
     * Provisions an invited user: creates a Keycloak account <em>without</em> credentials, assigns the given realm role
     * and asks Keycloak to send the invitation email in which the person sets their own password. No password is ever
     * chosen by, or passed through, hopps.
     * <p>
     * Sets {@code keycloakId} and {@code status} on the given member as a side effect, exactly like
     * {@link #createOwner(Member, String)} does for the founder. The status says whether the invitation email went out:
     * {@link MemberStatus#INVITED} if it did, {@link MemberStatus#INVITATION_FAILED} if it did not.
     *
     * @param user
     *            the member to provision; its email becomes the Keycloak username
     * @param roleName
     *            the realm role to assign, created on the fly if the realm does not have it yet
     *
     * @return whether this call created the account. False when an account for that email already existed and was
     *         linked instead — only an account we created ourselves may be removed again if persisting fails. A linked
     *         account that was never used gets the invitation like a new one. One its person signs in with already (a
     *         password or a brokered login, e.g. after they left their last organization and are invited again) gets no
     *         email from Keycloak: asking them to set a password would be wrong, so hopps sends its own notice.
     */
    @Override
    public InvitationResult inviteMember(Member user, String roleName) {
        RealmResource realmResource = keycloak.realm(realmName);
        UsersResource usersResource = realmResource.users();
        RoleRepresentation role = ensureRealmRole(realmResource, roleName);

        UserRepresentation userRepresentation = getInvitedUserRepresentation(user);
        Response response = usersResource.create(userRepresentation);
        int status = response.getStatus();

        // An account for this email can already exist — the person was invited to another organization before, or
        // logged in through a brokered identity provider. Link that account instead of failing the invitation.
        boolean userCreated = status != Response.Status.CONFLICT.getStatusCode();
        if (userCreated && response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
            String body = response.readEntity(String.class);
            throw new WebApplicationException("Could not create user, body: " + body, response);
        }
        response.close();

        String userId = findUserIdByEmail(usersResource, user.getEmail());
        if (!userCreated) {
            LOG.info("Keycloak account for {} already existed, linking it instead of creating a new one",
                    user.getEmail());
        }

        // Persist the stable Keycloak user id (sub) on the member so it can be linked by id, not by the mutable email.
        user.setKeycloakId(userId);

        usersResource.get(userId)
                .roles()
                .realmLevel()
                .add(List.of(role));

        if (!userCreated && isUsed(usersResource, userId)) {
            // Their person can log in already, so there is no password to set. hopps tells them itself.
            user.setStatus(MemberStatus.INVITED);
            return InvitationResult.linkedWithoutEmail();
        }

        boolean invitationSent = sendInvitationEmail(usersResource, userId);
        user.setStatus(invitationSent ? MemberStatus.INVITED : MemberStatus.INVITATION_FAILED);

        return InvitationResult.emailed(userCreated);
    }

    /** Whether someone signs in with the account: it has a password or a login at a brokered provider. */
    private static boolean isUsed(UsersResource usersResource, String userId) {
        var user = usersResource.get(userId);
        return !user.credentials().isEmpty() || !user.getFederatedIdentity().isEmpty();
    }

    /**
     * Deletes a Keycloak user. Failures are logged, not thrown: when undoing a failed request the original error is the
     * interesting one, and a deleted person is gone from hopps either way.
     */
    @Override
    public void deleteUser(String keycloakId) {
        try (Response response = keycloak.realm(realmName).users().delete(keycloakId)) {
            if (response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
                LOG.warn("Could not remove Keycloak user {}, status {}", keycloakId, response.getStatus());
            }
        } catch (Exception e) {
            LOG.warn("Could not remove Keycloak user {}", keycloakId, e);
        }
    }

    /**
     * Deletes the Keycloak user unless someone has set a password for it or logged in through a brokered provider.
     */
    @Override
    public AccountDeletion deleteIfUnused(String keycloakId) {
        try {
            if (isUsed(keycloak.realm(realmName).users(), keycloakId)) {
                LOG.info("Keeping Keycloak user {}: it has a password or a linked login", keycloakId);
                return AccountDeletion.IN_USE;
            }
            try (Response response = keycloak.realm(realmName).users().delete(keycloakId)) {
                if (response.getStatusInfo().getFamily() == Response.Status.Family.SUCCESSFUL) {
                    return AccountDeletion.DELETED;
                }
                LOG.warn("Could not remove unused Keycloak user {}, status {}", keycloakId, response.getStatus());
                return AccountDeletion.FAILED;
            }
        } catch (NotFoundException e) {
            return AccountDeletion.DELETED;
        } catch (Exception e) {
            LOG.warn("Could not remove unused Keycloak user {}", keycloakId, e);
            return AccountDeletion.FAILED;
        }
    }

    /**
     * Asks Keycloak to email the invitation link. Returns false instead of throwing when that fails — most commonly
     * because the realm has no SMTP server configured. The account is already usable at this point, and letting the
     * whole request fail here would leave the member unpersisted while the Keycloak user exists.
     */
    private boolean sendInvitationEmail(UsersResource usersResource, String userId) {
        try {
            usersResource.get(userId)
                    .executeActionsEmail(invitationClientId, invitationRedirectUri, invitationLifespanSeconds,
                            List.of(UPDATE_PASSWORD_ACTION, VERIFY_EMAIL_ACTION));
            return true;
        } catch (Exception e) {
            LOG.warn("Could not send the invitation email to user {} — is an SMTP server configured for realm {}?",
                    userId, realmName, e);
            return false;
        }
    }

    private static String findUserIdByEmail(UsersResource usersResource, String email) {
        return usersResource.searchByEmail(email, true)
                .stream()
                .findFirst()
                .map(UserRepresentation::getId)
                .orElseThrow(() -> new WebApplicationException(
                        "Keycloak user could not be found right after creating it",
                        Response.Status.INTERNAL_SERVER_ERROR));
    }

    private static UserRepresentation getUserRepresentation(Member user, String newPassword) {
        UserRepresentation userRepresentation = getUserRepresentation(user);

        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(newPassword);
        credential.setTemporary(false);
        userRepresentation.setCredentials(List.of(credential));
        return userRepresentation;
    }

    /** The fields both flows share. Credentials and required actions are added by the caller that needs them. */
    private static UserRepresentation getUserRepresentation(Member user) {
        UserRepresentation userRepresentation = new UserRepresentation();
        userRepresentation.setEnabled(true);
        userRepresentation.setFirstName(user.getFirstName());
        userRepresentation.setLastName(user.getLastName());
        userRepresentation.setEmail(user.getEmail());
        userRepresentation.setUsername(user.getEmail());
        return userRepresentation;
    }

    /**
     * The account of an invited user: no credentials, and a standing requirement to pick a password. Email verification
     * is only requested through the invitation link, not as a required action — an unverified account in a realm that
     * cannot send email would otherwise be stuck at login with no way forward.
     */
    private static UserRepresentation getInvitedUserRepresentation(Member user) {
        UserRepresentation userRepresentation = getUserRepresentation(user);
        userRepresentation.setEmailVerified(false);
        userRepresentation.setRequiredActions(List.of(UPDATE_PASSWORD_ACTION));
        return userRepresentation;
    }

    private RoleRepresentation ensureRealmRole(RealmResource realmResource, String ownerRoleName) {
        RoleRepresentation ownerRole;
        try {
            ownerRole = realmResource.roles().get(ownerRoleName).toRepresentation();
        } catch (Exception e) {
            ownerRole = new RoleRepresentation();
            ownerRole.setName(ownerRoleName);
            try {
                realmResource.roles().create(ownerRole);
            } catch (Exception roleException) {
                LOG.warn("Could not create owner role: {}", ownerRoleName, roleException);
            }

            ownerRole = realmResource.roles().get(ownerRoleName).toRepresentation();
        }
        return ownerRole;
    }
}
