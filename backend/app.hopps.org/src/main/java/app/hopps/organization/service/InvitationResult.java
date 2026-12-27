package app.hopps.organization.service;

/**
 * What {@link IdentityProvisioningService#inviteMember} did at the identity provider. Whether an email went out is the
 * status it sets on the member.
 *
 * @param accountCreated
 *            whether the call created the account. False when an account for that email already existed and was linked
 *            instead; only an account created by the call may be removed again if persisting fails.
 * @param noticeNeeded
 *            whether the provider linked an account the person already signs in with and told them nothing. hopps then
 *            sends its own notice ({@link MembershipNotifier}), as for a person who has a hopps account already.
 */
public record InvitationResult(boolean accountCreated, boolean noticeNeeded) {

    /** The provider emailed the person (or tried to, see the member's status). */
    public static InvitationResult emailed(boolean accountCreated) {
        return new InvitationResult(accountCreated, false);
    }

    /** An account the person already uses was linked without telling them. */
    public static InvitationResult linkedWithoutEmail() {
        return new InvitationResult(false, true);
    }
}
