package app.hopps.member.domain;

/**
 * Whether and how a member can log into hopps.
 * <p>
 * Keycloak never tells hopps that an invitation was completed, so the states that mean "has an account" differ only in
 * whether we have seen the person use it: {@link #INVITED} and {@link #INVITATION_FAILED} flip to {@link #ACTIVE} on
 * the first request that arrives with their token, which is proof enough that they got in. See
 * {@code SecurityUtils#recordAuthentication}.
 * <p>
 * The same states describe each membership ({@code MemberOrganization#getStatus()}): there an invitation turns
 * {@link #ACTIVE} only once the person works in exactly that organization, see {@code SecurityUtils#recordActivity}.
 * The member list shows the membership's status; the person's own one only says whether they have logged in at all.
 */
public enum MemberStatus {

    /** No Keycloak account. The person is listed in the organization but cannot log in. */
    NO_ACCESS,

    /** Account provisioned and the invitation email sent; the person still has to pick a password. */
    INVITED,

    /**
     * Account provisioned, but the invitation email could not be sent — most likely because the realm has no SMTP
     * server configured. The invitation has to be passed on by other means.
     */
    INVITATION_FAILED,

    /**
     * Has logged in: either the founder, who chose a password while registering, or an invited person who has since
     * shown up with a valid token.
     */
    ACTIVE,

    /**
     * Only on a membership, never on the person: the invitation was not taken up within the retention period
     * {@code hopps.retention.invitations}. The membership stays in the member list, gives no access, and inviting the
     * person again turns it back into an invitation.
     */
    EXPIRED
}
