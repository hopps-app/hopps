package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import jakarta.ws.rs.ClientErrorException;

/**
 * What an invitation gives a person: a membership in an organization, or an appointment as a manager of an association.
 * How a person is invited is the same for both ({@link AccountInvitations}); only what is written, and what the notice
 * to a person with an account says, differ. Every access has its own status and the name the person was invited under.
 */
public interface InvitationTarget {

    /** For log lines, e.g. "organization kaeltekrieger"; never anything about the invited person. */
    String describe();

    /** Whether the person holds this access already, decided on the person as loaded. */
    boolean heldBy(Member existing);

    /** The answer for a person who holds this access already (409 with a code of its own). */
    ClientErrorException alreadyHeld();

    /**
     * Whether a set-password link from the identity provider may be handed to the inviting person. Even then it is only
     * handed out on an installation with a single organization.
     */
    boolean mayHandOutSetupLink();

    /**
     * Stores a new person together with the new access, in one transaction. The access takes the status of the
     * invitation from the person (set by the identity provider call) and the name it went out under.
     *
     * @param accountCreated
     *            whether the invitation created the identity provider account, rather than linking one that existed
     */
    void persistNewPerson(Member member, boolean accountCreated);

    /**
     * Gives a person who already has an account the new access, with the person's row locked for the rest of the
     * transaction. See {@link PersistMemberDelegate#lockInvitedPerson} for the person's account.
     *
     * @param newIdentityId
     *            the identity provider account the invitation went to, if the person was not linked to it yet; null to
     *            keep the account as it is
     * @param newAccountCreated
     *            whether the invitation created that account, rather than linking one that existed already
     *
     * @return the stored person, including the new access
     *
     * @throws ClientErrorException
     *             {@link #alreadyHeld()} if the person holds the access by now
     * @throws InvitationChangedException
     *             if the person no longer exists or has another address by now
     */
    Member addToExistingPerson(Long memberId, String invitedEmail, String invitedFirstName, String invitedLastName,
            MemberStatus status, String newIdentityId, boolean newAccountCreated);

    /**
     * Sends hopps's own notice to a person who can log in already.
     *
     * @return whether it went out
     */
    boolean sendNotice(Member invited, Member invitedBy);

    /**
     * Records that the notice could not be sent: in the database, only on an access that is still
     * {@link MemberStatus#INVITED}, and on the person returned to the caller.
     */
    void markNoticeFailed(Member invited);
}
