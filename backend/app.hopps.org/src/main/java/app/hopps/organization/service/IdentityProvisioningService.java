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
     * provider to send an invitation the person uses to set their own password. Sets the identity provider's user id
     * and status on the given member.
     *
     * @param member
     *            the member to provision; its email becomes the username
     * @param roleName
     *            the role to assign, created on the fly if the provider doesn't have it yet
     *
     * @return whether this call created the account. False when an account for that email already existed and was
     *         linked instead — only an account created by this call may be removed again if persisting fails.
     */
    boolean inviteMember(Member member, String roleName);

    /**
     * Deletes a previously provisioned user again. Used to undo an invitation when persisting the member afterwards
     * fails, so a failed request does not leave a stray account behind.
     *
     * @param identityId
     *            the identity provider's user id, as set on the member by {@link #createOwner} or {@link #inviteMember}
     */
    void deleteUser(String identityId);

    /**
     * Deletes an account that was provisioned for an invitation, as long as it was never used: no password set and no
     * linked login at another provider. Used after an invitation moved to a corrected email address, so the account for
     * the wrong address does not stay behind. Failures are logged, not thrown.
     *
     * @param identityId
     *            the identity provider's user id of the account for the old address
     *
     * @return whether the account was deleted
     */
    boolean deleteUnusedUser(String identityId);

    /**
     * Revokes every set-password link still outstanding for an account, so that nobody who was handed one earlier can
     * still use it. Called before a person who has never logged in gets a membership in a further organization: a link
     * the first organization's admin got would otherwise let them log in as that person and into the new organization.
     *
     * @param identityId
     *            the identity provider's user id of the account
     *
     * @throws jakarta.ws.rs.WebApplicationException
     *             if the links could not be revoked; the caller must not add the membership then
     */
    void revokeSetupLinks(String identityId);

    /**
     * Whether {@link #inviteMember} emails the person also when it links an account that existed already. If not, the
     * person hears nothing from the identity provider about such an invitation.
     */
    boolean emailsLinkedAccounts();
}
