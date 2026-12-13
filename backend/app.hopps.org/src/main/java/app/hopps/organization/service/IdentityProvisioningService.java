package app.hopps.organization.service;

import app.hopps.member.domain.Member;

/**
 * Provisions member accounts with whichever identity provider the deployment is configured to use, selected via
 * {@code app.hopps.org.auth.provider}: {@link KeycloakIdentityProvisioningService} ({@code keycloak}, the default) or
 * {@link app.hopps.organization.service.authentik.AuthentikIdentityProvisioningService} ({@code authentik}).
 * {@link IdentityProvisioningServiceProducer} hands out the active one, so callers keep injecting this interface
 * without caring which provider is behind it.
 */
public interface IdentityProvisioningService {

    /**
     * Creates the account for an organization's founder, who picked their own password during registration. Sets the
     * identity provider's user id and {@link app.hopps.member.domain.MemberStatus#ACTIVE} on the given member.
     *
     * @param owner
     *            the founder to provision; its email becomes the username
     * @param newPassword
     *            the password the founder chose
     *
     * @throws jakarta.ws.rs.WebApplicationException
     *             if the account cannot be created, e.g. 409 because the provider already has one for that email
     */
    void createOwner(Member owner, String newPassword);

    /**
     * Provisions an invited user: creates an account without credentials, assigns the given role and asks the identity
     * provider to send an invitation the person uses to set their own password. An account that exists for the email
     * already is linked instead; one that was never used gets the invitation too, so its person can set a password.
     * Sets the identity provider's user id and status on the given member:
     * {@link app.hopps.member.domain.MemberStatus#INVITED} if the email went out,
     * {@link app.hopps.member.domain.MemberStatus#INVITATION_FAILED} if not. A set-password link for the inviting admin
     * is never made for an account that existed already.
     *
     * @param member
     *            the member to provision; its email becomes the username
     * @param roleName
     *            the role to assign, created on the fly if the provider doesn't have it yet
     *
     * @return whether the account was created, and whether hopps has to tell the person itself because the provider
     *         linked an account they use already and sent nothing
     */
    InvitationResult inviteMember(Member member, String roleName);

    /**
     * Deletes a user hopps provisioned: to undo a registration that failed after the account was created, and when the
     * person behind it is deleted ({@link IdentityAccountCleanup}). Failures are logged, not thrown.
     *
     * @param identityId
     *            the identity provider's user id, as set on the member by {@link #createOwner} or {@link #inviteMember}
     */
    void deleteUser(String identityId);

    /**
     * Deletes an account that was provisioned for an invitation, as long as it was never used: no password set and no
     * linked login at another provider. Used when persisting an invitation fails, and when a person who never worked in
     * hopps is deleted ({@link IdentityAccountCleanup}). Failures are logged, not thrown.
     *
     * @param identityId
     *            the identity provider's user id
     *
     * @return whether the account was deleted
     */
    default boolean deleteUnusedUser(String identityId) {
        return deleteIfUnused(identityId) == AccountDeletion.DELETED;
    }

    /**
     * Like {@link #deleteUnusedUser}, but tells a used account apart from a failure, so a caller can try again later
     * ({@code InvitationRetention}). An account that no longer exists counts as deleted.
     *
     * @param identityId
     *            the identity provider's user id
     *
     * @return what became of the account
     */
    AccountDeletion deleteIfUnused(String identityId);

    /** What became of an account hopps tried to delete as unused ({@link #deleteIfUnused}). */
    enum AccountDeletion {
        /** The account is gone, also when it was gone already. */
        DELETED,
        /** The account was used, so it stays. */
        IN_USE,
        /** The identity provider could not be asked or refused the deletion; the account may still exist. */
        FAILED
    }
}
