package app.hopps.organization.service;

import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.IdentityAccountReleasedEvent;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.IdentityProvisioningService.AccountDeletion;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.verband.repository.VerbandManagerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;

import java.time.Instant;

@ApplicationScoped
@SuppressWarnings("java:S6813")
public class PersistMemberDelegate {

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    TenancyService tenancyService;

    @Inject
    Event<IdentityAccountReleasedEvent> accountReleased;

    @Inject
    IdentityProvisioningService identityProvisioningService;

    /**
     * Links an invited member to their organization and persists them. {@code Member} owns the {@code member_verein}
     * join table, so persisting the member is what writes the association.
     * <p>
     * A separate bean on purpose, mirroring {@link PersistOrganizationDelegate}: the Keycloak call in
     * {@link OrganizationMemberService} has to stay outside this transaction, and calling a {@code @Transactional}
     * method on {@code this} would not trigger the interceptor.
     * <p>
     * The organization the caller hands in was read before this transaction began and is therefore detached from its
     * session. So it is re-read here, inside the transaction, before the new membership is wired in.
     * <p>
     * The membership takes the invitation's status from the member (set by the identity provider call), the name it was
     * sent to and the time it was sent.
     *
     * @param accountCreated
     *            whether the invitation created the identity provider account, rather than linking one that existed
     *            already
     */
    @Transactional
    public void persistMember(@Valid Member member, Organization organization, Role role, boolean accountCreated) {
        requireOwnerAssignableLocked(organization, role);
        Organization attached = organizationRepository.findById(organization.getId());
        if (attached == null) {
            throw new NotFoundException("Organization " + organization.getId() + " no longer exists");
        }

        MemberOrganization membership = member.addOrganization(attached, role);
        // The membership remembers how the invitation went and the name it went out under.
        membership.setStatus(member.getStatus());
        membership.setInvitedFirstName(member.getFirstName());
        membership.setInvitedLastName(member.getLastName());
        membership.setCreatedByInvitation(accountCreated);
        membership.setInvitedAt(Instant.now());
        attached.addMember(member, role);
        memberRepository.persist(member);
    }

    /**
     * Adds a person who already has an account to a further organization. Only a new membership is written: the
     * account, its name, email and other memberships stay as they are. The membership gets the given invitation status
     * and the name the person was invited with.
     * <p>
     * The one exception is a person who has never logged in and whose invitation just went to an identity provider
     * account they were not linked to yet (they had none, or it was gone): that account becomes theirs, along with the
     * invitation's status, as otherwise they could set a password but never get in. The person is locked for the rest
     * of the transaction, so a correction of their own invitation elsewhere cannot run at the same time, and they must
     * still have the address they were invited at: if a correction moved them to another address meanwhile, they are no
     * longer the invited person.
     *
     * @param memberId
     *            the person with the existing account
     * @param invitedEmail
     *            the address the invitation was sent to
     * @param organization
     *            the organization they are added to, read before this transaction
     * @param role
     *            the role they get there
     * @param invitedFirstName
     *            the first name entered with the invitation, listed until the person works in the organization
     * @param invitedLastName
     *            the last name entered with the invitation
     * @param status
     *            how far the invitation got, {@link MemberStatus#INVITED} or {@link MemberStatus#INVITATION_FAILED}
     * @param newIdentityId
     *            the identity provider account the invitation went to, if the person was not linked to it yet; null to
     *            keep the account as it is
     * @param newAccountCreated
     *            whether the invitation created that account, rather than linking one that existed already
     *
     * @return the stored member, including the new membership
     *
     * @throws AlreadyMemberException
     *             if the person belongs to the organization already
     * @throws InvitationChangedException
     *             if the person no longer exists or has another address by now
     */
    @Transactional
    public Member addMembership(Long memberId, String invitedEmail, Organization organization, Role role,
            String invitedFirstName, String invitedLastName, MemberStatus status, String newIdentityId,
            boolean newAccountCreated) {
        // The organization before the person, in the order removing a member takes the two locks.
        requireOwnerAssignableLocked(organization, role);
        Member stored = lockInvitedPerson(memberId, invitedEmail);
        Organization attached = organizationRepository.findById(organization.getId());
        if (attached == null) {
            throw new NotFoundException("Organization " + organization.getId() + " no longer exists");
        }
        // Reading the memberships also loads them for the caller, who works with the member after this transaction.
        if (stored.membershipIn(attached).isPresent()) {
            throw new AlreadyMemberException();
        }
        boolean tookOver = takeOverInvitedAccount(stored, status, newIdentityId, newAccountCreated);

        MemberOrganization membership = stored.addOrganization(attached, role);
        membership.setStatus(status);
        membership.setInvitedFirstName(invitedFirstName);
        membership.setInvitedLastName(invitedLastName);
        membership.setInvitedAt(Instant.now());
        if (tookOver) {
            membership.setCreatedByInvitation(newAccountCreated);
        }
        return stored;
    }

    /**
     * Refuses the owner's role in an organization of an association, decided on the organization as stored under its
     * row lock ({@link OrganizationRepository#lockForOwnerChange}): the check before the invitation went out read the
     * organization at the start of the request, and the platform admin may have attached it to an association since.
     * Attaching takes the same lock, so either it comes first and the owner is refused here, or it comes after and
     * turns the new owner into an admin like the others. Other roles need neither the lock nor the check.
     *
     * @throws BadRequestException
     *             if the role is the owner's and the organization belongs to an association
     */
    private void requireOwnerAssignableLocked(Organization organization, Role role) {
        if (role == null || !role.isOwnerRole()) {
            return;
        }
        organizationRepository.lockForOwnerChange(organization);
        if (!tenancyService.isSingle() && organizationRepository.belongsToVerband(organization)) {
            throw new BadRequestException("An organization of an association has no owners; the association's "
                    + "managers act as its owners");
        }
    }

    /**
     * Locks the row of a person with an account who is being invited into something further (a membership, an
     * appointment as association manager) for the rest of the transaction, so a correction of their own invitation
     * elsewhere cannot run at the same time. Needs an open transaction.
     *
     * @return the person as stored
     *
     * @throws InvitationChangedException
     *             if the person no longer exists or no longer has the address they were invited at: if a correction
     *             moved them to another address meanwhile, they are no longer the invited person
     */
    public Member lockInvitedPerson(Long memberId, String invitedEmail) {
        Member stored = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        if (stored == null || !stored.getEmail().equalsIgnoreCase(invitedEmail)) {
            throw new InvitationChangedException("Member " + memberId + " no longer has the invited address");
        }
        return stored;
    }

    /**
     * Links a person who has never logged in to the identity provider account their invitation just went to, if they
     * were not linked to it yet (they had none, or it was gone), along with the invitation's status: otherwise they
     * could set a password but never get in. Call it on a person locked by {@link #lockInvitedPerson}.
     *
     * @param newIdentityId
     *            the account the invitation went to, or null to keep the account as it is
     * @param accountCreated
     *            whether the invitation created that account, rather than linking one that existed already
     *
     * @return whether the person was linked to the new account
     */
    public static boolean takeOverInvitedAccount(Member stored, MemberStatus status, String newIdentityId,
            boolean accountCreated) {
        if (newIdentityId == null || stored.getStatus() == MemberStatus.ACTIVE) {
            return false;
        }
        stored.setKeycloakId(newIdentityId);
        stored.setStatus(status);
        stored.setAccountCreatedByHopps(accountCreated);
        return true;
    }

    /**
     * Deletes a person who has neither a membership nor an appointment as association manager left, as stored, and
     * clears them as the responsible person of any bommel first. Their identity provider account goes with them if
     * hopps created it ({@link #deletePerson}). Call it with the person's row locked, after their last access was
     * removed.
     *
     * @return whether the person was deleted
     */
    public boolean deleteIfWithoutAccess(Member member) {
        memberRepository.flush();
        long memberships = memberRepository.getEntityManager()
                .createQuery("select count(mo) from MemberOrganization mo where mo.member.id = :memberId", Long.class)
                .setParameter("memberId", member.id)
                .getSingleResult();
        if (memberships > 0 || verbandManagerRepository.isManagerAnywhere(member.id)) {
            return false;
        }
        deletePerson(member);
        return true;
    }

    /**
     * Deletes the person, after clearing them as the responsible person of any bommel. An identity provider account
     * hopps created for them ({@link Member#isAccountCreatedByHopps()}) is deleted once the transaction has committed
     * ({@link IdentityAccountReleasedEvent}), for a person who never worked in hopps only if it was never used; an
     * account that existed before hopps linked it stays.
     */
    private void deletePerson(Member member) {
        bommelRepository.update("responsibleMember = null where responsibleMember = ?1", member);
        if (member.isAccountCreatedByHopps() && member.getKeycloakId() != null) {
            accountReleased.fire(new IdentityAccountReleasedEvent(member.getKeycloakId(),
                    member.getStatus() != MemberStatus.ACTIVE));
        }
        memberRepository.delete(member);
    }

    /**
     * Records that the notice about a new membership could not be sent. Only touches a membership that is still
     * {@link MemberStatus#INVITED}, so it never undoes a person having started to work in the organization meanwhile:
     * one conditional update, decided by the database on the row as it is, rather than a status read before.
     */
    @Transactional
    public void markInvitationFailed(Long memberId, Organization organization) {
        memberRepository.getEntityManager()
                .createQuery("update MemberOrganization mo set mo.status = :failed"
                        + " where mo.member.id = :memberId and mo.organization.id = :organizationId"
                        + " and mo.status = :invited")
                .setParameter("failed", MemberStatus.INVITATION_FAILED)
                .setParameter("memberId", memberId)
                .setParameter("organizationId", organization.getId())
                .setParameter("invited", MemberStatus.INVITED)
                .executeUpdate();
    }

    /**
     * Corrects the name of a member in the organization of the request. While the membership there is pending, the name
     * the invitation went out under changes, and the person's own name stays, as it belongs to their account and shows
     * in every other organization. The exception is a person who exists for this invitation alone (see
     * {@link #isOwnedByInvitation}): their account is the invitation's, so its name is corrected too, and a typo fixed
     * before the first login stays fixed once the membership is active. Once the membership is
     * {@link MemberStatus#ACTIVE}, the person's name changes, but only if the caller may rename the person: with
     * several organizations, the name shows in all of them, and only the person changes it.
     *
     * @param firstName
     *            the first name sent with the correction, or null if none was sent
     * @param lastName
     *            the last name sent with the correction, or null if none was sent
     * @param mayRenamePerson
     *            whether the name of a person who works in the organization may be changed here
     *
     * @return the stored member
     *
     * @throws NameManagedByPersonException
     *             if the membership is active, the person may not be renamed here, and a sent name differs from theirs
     */
    @Transactional
    public Member correctName(Long memberId, Organization organization, String firstName, String lastName,
            boolean mayRenamePerson) {
        // Locked, so whether the person exists for the invitation alone cannot change until the name is written.
        Member stored = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        if (stored == null) {
            throw new NotFoundException("Member " + memberId + " no longer exists");
        }
        MemberOrganization membership = stored.membershipIn(organization)
                .orElseThrow(() -> new NotFoundException("Member " + memberId + " left the organization"));
        // Decided on the membership as read under the lock, so an invitation accepted meanwhile counts as active.
        if (membership.getStatus() == MemberStatus.ACTIVE && !mayRenamePerson
                && (differs(firstName, stored.getFirstName()) || differs(lastName, stored.getLastName()))) {
            throw new NameManagedByPersonException();
        }
        if (membership.getStatus() != MemberStatus.ACTIVE) {
            correctInvitationName(membership, firstName, lastName);
        }
        if (membership.getStatus() == MemberStatus.ACTIVE || isOwnedByInvitation(stored, organization,
                verbandManagerRepository.isManagerAnywhere(stored.id))) {
            correctAccountName(stored, firstName, lastName);
        }
        return stored;
    }

    /** Whether a name was sent and is not the one stored. */
    private static boolean differs(String sent, String stored) {
        return sent != null && !sent.equals(stored);
    }

    private static void correctInvitationName(MemberOrganization membership, String firstName, String lastName) {
        if (firstName != null) {
            membership.setInvitedFirstName(firstName);
        }
        if (lastName != null) {
            membership.setInvitedLastName(lastName);
        }
    }

    private static void correctAccountName(Member member, String firstName, String lastName) {
        if (firstName != null) {
            member.setFirstName(firstName);
        }
        if (lastName != null) {
            member.setLastName(lastName);
        }
    }

    /**
     * Whether the person exists for their pending invitation into this organization alone: it is their only membership,
     * they manage no association (an appointment counts like another membership), the invitation created their identity
     * provider account, and they have never logged in. Only such a person's account name is corrected with the
     * invitation's, and only their identity provider account is deleted when a correction of the address withdraws the
     * invitation; anyone else keeps their account.
     *
     * @param managesAnAssociation
     *            whether the person manages any association ({@link VerbandManagerRepository#isManagerAnywhere})
     */
    public static boolean isOwnedByInvitation(Member member, Organization organization, boolean managesAnAssociation) {
        if (managesAnAssociation || member.getStatus() == MemberStatus.ACTIVE
                || member.getMemberships().size() != 1) {
            return false;
        }
        return member.membershipIn(organization)
                .filter(membership -> membership.getStatus() != MemberStatus.ACTIVE)
                .filter(MemberOrganization::isCreatedByInvitation)
                .isPresent();
    }

    /**
     * Withdraws a pending invitation: like {@link #removeMembership}, but only while the membership is still pending.
     * The membership row is read with a row lock before deciding, so the person's first request in the organization,
     * which activates it with an update of that row, either comes first and is seen here, or waits and then finds the
     * row gone. A membership (or person) that is gone already is the end state asked for.
     *
     * @throws InvitationChangedException
     *             if the person started to work in the organization meanwhile
     */
    @Transactional
    public void withdrawInvitation(Long memberId, Organization organization) {
        Member stored = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        if (stored == null) {
            return;
        }
        MemberOrganization membership = lockMembership(memberId, organization.getId());
        if (membership == null) {
            return;
        }
        if (membership.getStatus() == MemberStatus.ACTIVE) {
            throw new InvitationChangedException("The invitation of member " + memberId + " is no longer pending");
        }
        removeMembership(memberId, organization);
    }

    /**
     * Takes a person out of an organization: the membership and the role on it go, they are no longer the responsible
     * person of any of its bommels (also when they stay in another organization), and a person without any membership
     * left is deleted, unless they manage an association and so still work in hopps. A deleted person's identity
     * provider account is deleted too if hopps created it ({@link #deletePerson}).
     */
    @Transactional
    public void removeMembership(Long memberId, Organization organization) {
        // Locked like when a membership is added, so one being added right now is either committed and counted
        // below, or waits and then finds the person as this leaves them.
        Member member = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        Organization attached = organizationRepository.findById(organization.getId());
        if (member == null || attached == null) {
            return;
        }
        // A former member is no longer responsible for any bommel of the organization, even if they stay in another.
        bommelRepository.clearResponsibleMember(member, attached);
        // Role lives on the same membership row, so removing it takes the role with it.
        member.removeOrganization(attached);

        // An association manager needs no membership: they stay, and keep their access through the association.
        if (countOtherMemberships(member.id, attached.getId()) == 0
                && !verbandManagerRepository.isManagerAnywhere(member.id)) {
            // Also clears bommels outside their organizations (stored before body ids were checked).
            deletePerson(member);
        }
    }

    /**
     * Deletes an invitation into an organization that was not taken up in time: still pending and sent before the
     * cutoff ({@code InvitationRetention}). The person goes with it if it was all they had in hopps (no other
     * membership, no appointment as association manager), and so does the identity provider account hopps created for
     * them, but only if it was never used. That account is deleted first, under the lock on the person: if the identity
     * provider fails, nothing changes and the next run tries again.
     *
     * @return whether the invitation was deleted; false if it was taken up, sent again or deleted meanwhile
     *
     * @throws IllegalStateException
     *             if the identity provider could not delete the account
     */
    @Transactional
    public boolean removeExpiredInvitation(Long memberId, Long organizationId, Instant cutoff) {
        Member member = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        if (member == null) {
            return false;
        }
        MemberOrganization membership = lockMembership(memberId, organizationId);
        if (membership == null || membership.getStatus() == MemberStatus.ACTIVE || membership.getInvitedAt() == null
                || !membership.getInvitedAt().isBefore(cutoff)) {
            return false;
        }
        boolean personGoes = countOtherMemberships(memberId, organizationId) == 0
                && !verbandManagerRepository.isManagerAnywhere(memberId);
        if (personGoes && member.isAccountCreatedByHopps() && member.getKeycloakId() != null) {
            AccountDeletion deletion = identityProvisioningService.deleteIfUnused(member.getKeycloakId());
            if (deletion == AccountDeletion.FAILED) {
                throw new IllegalStateException("Could not delete the identity provider account of member " + memberId);
            }
            // Deleted, or kept because it was used: either way it is not to be deleted again with the person.
            member.setAccountCreatedByHopps(false);
        }
        removeMembership(memberId, membership.getOrganization());
        return true;
    }

    /** The person's membership in the organization, read from the database and locked; null if there is none. */
    private MemberOrganization lockMembership(Long memberId, Long organizationId) {
        return memberRepository.getEntityManager()
                .createQuery("select mo from MemberOrganization mo"
                        + " where mo.member.id = :memberId and mo.organization.id = :organizationId",
                        MemberOrganization.class)
                .setParameter("memberId", memberId)
                .setParameter("organizationId", organizationId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .setMaxResults(1)
                .getResultList()
                .stream()
                .findFirst()
                .orElse(null);
    }

    /**
     * How many memberships the person has besides the one in the given organization, counted in the database rather
     * than taken from the memberships loaded before a lock.
     */
    private long countOtherMemberships(Long memberId, Long organizationId) {
        return memberRepository.getEntityManager()
                .createQuery("select count(mo) from MemberOrganization mo"
                        + " where mo.member.id = :memberId and mo.organization.id <> :organizationId", Long.class)
                .setParameter("memberId", memberId)
                .setParameter("organizationId", organizationId)
                .getSingleResult();
    }
}
