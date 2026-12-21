package app.hopps.verband.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.service.InvitationChangedException;
import app.hopps.organization.service.PersistMemberDelegate;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.NotFoundException;

/**
 * Writes appointments of association managers, each in a transaction of its own. A separate bean on purpose, like
 * {@link PersistMemberDelegate}: the identity provider call and the notice in {@link VerbandManagerService} stay
 * outside these transactions, and calling a {@code @Transactional} method on {@code this} would not start one.
 */
@ApplicationScoped
@SuppressWarnings("java:S6813")
public class VerbandManagerDelegate {

    @Inject
    MemberRepository memberRepository;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    PersistMemberDelegate persistMemberDelegate;

    /**
     * Stores a new person together with their appointment. The appointment takes the invitation's status from the
     * person (set by the identity provider call) and the name it went out under.
     *
     * @param accountCreated
     *            whether the invitation created the identity provider account, rather than linking one that existed
     */
    @Transactional
    public void persistNewManager(@Valid Member member, long verbandId, boolean accountCreated) {
        Verband verband = requireActive(verbandId);
        memberRepository.persist(member);
        VerbandManager appointment = new VerbandManager(verband, member);
        appointment.setStatus(member.getStatus());
        appointment.setInvitedFirstName(member.getFirstName());
        appointment.setInvitedLastName(member.getLastName());
        appointment.setCreatedByInvitation(accountCreated);
        verbandManagerRepository.persist(appointment);
    }

    /**
     * Appoints a person who already has an account. Only the appointment is written: the account, its name, email,
     * memberships and other appointments stay as they are, except for a person who never logged in and whose invitation
     * just went to an identity provider account they were not linked to yet (see
     * {@link PersistMemberDelegate#takeOverInvitedAccount}). The person is locked for the rest of the transaction, like
     * when they are added to an organization.
     *
     * @return the stored person
     *
     * @throws AlreadyManagerException
     *             if the person manages the association already
     * @throws InvitationChangedException
     *             if the person no longer exists or has another address by now
     */
    @Transactional
    public Member addAppointment(Long memberId, String invitedEmail, long verbandId, String invitedFirstName,
            String invitedLastName, MemberStatus status, String newIdentityId, boolean newAccountCreated) {
        Member stored = persistMemberDelegate.lockInvitedPerson(memberId, invitedEmail);
        Verband verband = requireActive(verbandId);
        if (verbandManagerRepository.findAppointment(verbandId, memberId).isPresent()) {
            throw new AlreadyManagerException();
        }
        boolean tookOver = PersistMemberDelegate.takeOverInvitedAccount(stored, status, newIdentityId,
                newAccountCreated);

        VerbandManager appointment = new VerbandManager(verband, stored);
        appointment.setStatus(status);
        appointment.setInvitedFirstName(invitedFirstName);
        appointment.setInvitedLastName(invitedLastName);
        appointment.setCreatedByInvitation(tookOver && newAccountCreated);
        verbandManagerRepository.persist(appointment);
        return stored;
    }

    /**
     * Records that the notice about an appointment could not be sent, only on an appointment that is still
     * {@link MemberStatus#INVITED}.
     */
    @Transactional
    public void markInvitationFailed(long verbandId, long memberId) {
        verbandManagerRepository.markInvitationFailed(verbandId, memberId);
    }

    /** The person's appointment for the association with the person loaded, as stored now. */
    @Transactional
    public VerbandManager findAppointment(long verbandId, long memberId) {
        VerbandManager appointment = verbandManagerRepository.findAppointment(verbandId, memberId)
                .orElseThrow(() -> new NotFoundException("No manager " + memberId + " of association " + verbandId));
        // Loaded for the caller, who works with it after this transaction.
        appointment.getMember().getFirstName();
        return appointment;
    }

    /**
     * Ends a person's appointment for the association. The association's row is locked first, so removals of its
     * managers happen one after the other and two managers who remove each other at the same moment cannot both pass
     * the check that somebody still manages it; the person's row is locked like when they are added. A person left
     * without any membership or appointment is deleted, and with them the identity provider account hopps created for
     * them.
     *
     * @param keepLastManager
     *            whether somebody must still manage the association afterwards, directly or through an association
     *            above it; only the platform admin may remove the last manager
     *
     * @throws NotFoundException
     *             if the person has no appointment for the association itself
     * @throws LastManagerException
     *             if {@code keepLastManager} is set and nobody else would manage the association
     */
    @Transactional
    public void removeAppointment(long verbandId, long memberId, boolean keepLastManager) {
        verbandRepository.lockForManagerChange(verbandId);
        Member member = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        VerbandManager appointment = member == null
                ? null
                : verbandManagerRepository.findAppointment(verbandId, memberId).orElse(null);
        if (appointment == null) {
            throw new NotFoundException("No manager " + memberId + " of association " + verbandId);
        }
        if (keepLastManager && verbandRepository.countManagersExcept(verbandId, memberId) == 0) {
            throw new LastManagerException();
        }
        verbandManagerRepository.delete(appointment);
        persistMemberDelegate.deleteIfWithoutAccess(member);
    }

    private Verband requireActive(long verbandId) {
        Verband verband = verbandRepository.findById(verbandId);
        if (verband == null || verband.getDeletedAt() != null) {
            throw new NotFoundException("Association " + verbandId + " no longer exists");
        }
        return verband;
    }
}
