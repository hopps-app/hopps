package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Permission;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.model.MemberUpdateInput;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.domain.EmailAddress;
import app.hopps.shared.security.AccessService;
import app.hopps.shared.security.OrganizationResolver;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.verband.repository.VerbandManagerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Adds a person to an existing organization and gives them access to the app. Unlike the founder, who picks a password
 * while registering the organization, an invited user gets a credential-less identity provider account plus an
 * invitation email in which they choose their own password
 */
@ApplicationScoped
public class OrganizationMemberService {

    private static final Logger LOG = LoggerFactory.getLogger(OrganizationMemberService.class);

    @Inject
    Validator validator;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    IdentityProvisioningService identityProvisioningService;

    @Inject
    PersistMemberDelegate persistenceDelegate;

    @Inject
    AccessService accessService;

    @Inject
    MembershipNotifier membershipNotifier;

    @Inject
    TenancyService tenancyService;

    @Inject
    OrganizationResolver organizationResolver;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    AccountInvitations accountInvitations;

    /**
     * Invites a person into the organization. Someone new gets an account at the identity provider, which emails them
     * the invitation. Someone who already has a hopps account (from another organization) keeps it: they get the
     * membership right away and a notice from hopps itself. The inviting member cannot tell the two apart, since the
     * new membership is listed with the entered name and the status of the email either way.
     *
     * @param organization
     *            the organization to add the person to
     * @param member
     *            the person to add, not yet persisted and without a Keycloak id
     * @param role
     *            the role the person gets in the organization
     * @param currentUser
     *            the member making the request, who needs {@link Permission#MANAGE_MEMBERS}, and
     *            {@link Permission#MANAGE_OWNERS} to invite an owner
     *
     * @return the persisted member, whose membership in the organization says whether the invitation email or notice
     *         went out ({@link MemberStatus#INVITED}) or not ({@link MemberStatus#INVITATION_FAILED})
     *
     * @throws ForbiddenException
     *             if the current user may not manage members, or not owners when the role is the owner's
     * @throws BadRequestException
     *             if the role cannot be assigned
     * @throws ConstraintViolationException
     *             if the member is missing required fields
     * @throws AlreadyMemberException
     *             if the person already belongs to the organization
     * @throws jakarta.ws.rs.WebApplicationException
     *             if the identity provider account cannot be provisioned
     */
    public Member addMember(Organization organization, Member member, Role role, Member currentUser) {
        accessService.require(currentUser, Permission.MANAGE_MEMBERS, organization);
        requireAssignable(role, organization);
        requireManageOwnersIfOwnerRole(role, currentUser, organization);

        LOG.info("Adding a member to organization {}", organization.getSlug());

        Member added = accountInvitations.invite(member, new MembershipTarget(organization, role), currentUser);

        LOG.info("Added member {} to organization {} as {}", added.id, organization.getSlug(), role);
        return added;
    }

    /**
     * A membership in an organization with a role, as the target of an invitation ({@link AccountInvitations}). The
     * person's row is locked while the membership is written ({@link PersistMemberDelegate#addMembership}).
     */
    private final class MembershipTarget implements InvitationTarget {

        private final Organization organization;
        private final Role role;

        MembershipTarget(Organization organization, Role role) {
            this.organization = organization;
            this.role = role;
        }

        @Override
        public String describe() {
            return "organization " + organization.getSlug();
        }

        @Override
        public boolean heldBy(Member existing) {
            return existing.membershipIn(organization).isPresent();
        }

        @Override
        public ClientErrorException alreadyHeld() {
            return new AlreadyMemberException();
        }

        @Override
        public boolean mayHandOutSetupLink() {
            return true;
        }

        @Override
        public void persistNewPerson(Member member, boolean accountCreated) {
            persistenceDelegate.persistMember(member, organization, role, accountCreated);
        }

        @Override
        public Member addToExistingPerson(Long memberId, String invitedEmail, String invitedFirstName,
                String invitedLastName, MemberStatus status, String newIdentityId) {
            return persistenceDelegate.addMembership(memberId, invitedEmail, organization, role, invitedFirstName,
                    invitedLastName, status, newIdentityId);
        }

        @Override
        public boolean sendNotice(Member invited, Member invitedBy) {
            return membershipNotifier.notifyAddedToOrganization(invited, organization, role, invitedBy);
        }

        @Override
        public void markNoticeFailed(Member invited) {
            persistenceDelegate.markInvitationFailed(invited.id, organization);
            invited.membershipIn(organization)
                    .ifPresent(membership -> membership.setStatus(MemberStatus.INVITATION_FAILED));
        }
    }

    /**
     * Gives a member of the organization another role. It applies with their next request, since permissions are read
     * from the membership on every request.
     *
     * @param organization
     *            the current user's organization
     * @param memberId
     *            the member whose role changes
     * @param role
     *            the new role
     * @param currentUser
     *            the member making the request, who needs {@link Permission#MANAGE_ROLES}, and
     *            {@link Permission#MANAGE_OWNERS} to make someone an owner or to change an owner
     *
     * @return the member, now holding the new role
     *
     * @throws ForbiddenException
     *             if the current user may not manage roles, or not owners when the new or the current role is the
     *             owner's
     * @throws BadRequestException
     *             if no role or a role that cannot be assigned is given
     * @throws NotFoundException
     *             if no member with that id belongs to the organization
     * @throws ClientErrorException
     *             (409 Conflict) if the member is the current user, as nobody changes their own role
     * @throws LastOwnerException
     *             if the member is the last owner, who stays
     * @throws RoleFromIdentityProviderException
     *             if the role comes from a group at the identity provider
     */
    @Transactional
    public Member changeRole(Organization organization, long memberId, Role role, Member currentUser) {
        accessService.require(currentUser, Permission.MANAGE_ROLES, organization);
        requireAssignable(role, organization);
        requireManageOwnersIfOwnerRole(role, currentUser, organization);

        Member member = memberRepository.findById(memberId);
        if (member == null || member.getRole(organization).isEmpty()) {
            throw new NotFoundException("No member " + memberId + " in organization " + organization.getSlug());
        }
        if (Objects.equals(member.id, currentUser.id)) {
            throw new ClientErrorException("Members cannot change their own role", Response.Status.CONFLICT);
        }
        requireRoleNotFromIdentityProvider(member, organization);
        // The role as stored under the lock: one read before would miss someone made an owner meanwhile, and let the
        // board change an owner's role.
        Role currentRole = lockAndReadRole(organization, member)
                .orElseThrow(() -> new NotFoundException(
                        "No member " + memberId + " in organization " + organization.getSlug()));
        requireManageOwnersIfOwnerRole(currentRole, currentUser, organization);
        // The organization of the request was read before the lock: the platform admin may have attached it to an
        // association since, and attaching takes the same lock.
        if (role.isOwnerRole() && belongsToVerband(organization)) {
            throw new BadRequestException("An organization of an association has no owners; the association's "
                    + "managers act as its owners");
        }
        if (currentRole.isOwnerRole() && !role.isOwnerRole()) {
            requireAnotherOwnerLocked(organization, member);
        }

        member.changeRole(organization, role);
        LOG.info("Changed role of member {} in organization {} to {}", member.getEmail(), organization.getSlug(),
                role);
        return member;
    }

    /**
     * Refuses to change or end a membership whose role comes from a group at the identity provider.
     *
     * @throws RoleFromIdentityProviderException
     *             if it does
     */
    private static void requireRoleNotFromIdentityProvider(Member member, Organization organization) {
        if (member.membershipIn(organization).map(MemberOrganization::isRoleFromIdentityProvider).orElse(false)) {
            throw new RoleFromIdentityProviderException();
        }
    }

    /**
     * Corrects a member's name and, while their invitation into the organization is pending, their email address.
     * <p>
     * A pending invitation never changes the person behind it: a corrected name goes to the name the invitation went
     * out under, and a corrected address never takes the person's account along. Only a person who exists for this
     * invitation alone (their only membership, an identity provider account the invitation created, never logged in)
     * gets a corrected name on their account too. A corrected address is always invited like any other
     * ({@link #addMember}), with a new id, and the old invitation is withdrawn: a person with another membership or an
     * account from before keeps it, a person who existed for the invitation alone is deleted with their unused account.
     * So the answer does not tell whether the new address belongs to an account, except when it belongs to a member of
     * this organization. Whether the address may be corrected at all depends on the membership in this organization,
     * not on whether the person has logged in elsewhere.
     *
     * @param organization
     *            the current user's organization
     * @param memberId
     *            the member to correct
     * @param input
     *            the corrected details; fields left out keep their value
     * @param currentUser
     *            the member making the request, who needs {@link Permission#MANAGE_MEMBERS}, and
     *            {@link Permission#MANAGE_OWNERS} to correct the address of an owner's invitation
     *
     * @return the member with the corrected details, or the new invitation if the address went to a new person
     *
     * @throws ForbiddenException
     *             if the current user may not manage members, or not owners when an owner's invitation gets a new
     *             address
     * @throws NotFoundException
     *             if no member with that id belongs to the organization
     * @throws ConstraintViolationException
     *             if a name is blank or the email is invalid
     * @throws ClientErrorException
     *             (409 Conflict) if the email would change while the member works in the organization already
     * @throws NameManagedByPersonException
     *             if the name of a member who works in the organization would change while there can be several
     *             organizations; only the person changes it then, in their profile
     * @throws AlreadyMemberException
     *             if the new email belongs to a member of the organization
     */
    public Member updateMember(Organization organization, long memberId, MemberUpdateInput input,
            Member currentUser) {
        accessService.require(currentUser, Permission.MANAGE_MEMBERS, organization);

        Member stored = memberRepository.findById(memberId);
        MemberOrganization membership = stored == null ? null : stored.membershipIn(organization).orElse(null);
        if (membership == null) {
            throw new NotFoundException("No member " + memberId + " in organization " + organization.getSlug());
        }
        boolean pending = membership.getStatus() != MemberStatus.ACTIVE;

        // Only names actually sent are corrected.
        String sentFirstName = valueOr(input.firstName(), null);
        String sentLastName = valueOr(input.lastName(), null);
        String sentEmail = valueOr(input.email(), null);

        // The details as they are to stand: while pending, the invitation's name rather than the account's.
        Member corrected = new Member();
        corrected.id = stored.id;
        corrected.setFirstName(valueOr(sentFirstName,
                pending ? valueOr(membership.getInvitedFirstName(), stored.getFirstName()) : stored.getFirstName()));
        corrected.setLastName(valueOr(sentLastName,
                pending ? valueOr(membership.getInvitedLastName(), stored.getLastName()) : stored.getLastName()));
        corrected.setEmail(sentEmail == null ? stored.getEmail() : EmailAddress.normalize(sentEmail));
        corrected.setKeycloakId(stored.getKeycloakId());
        corrected.setStatus(stored.getStatus());

        Set<ConstraintViolation<Member>> violations = validator.validate(corrected);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        boolean emailChanged = !corrected.getEmail().equalsIgnoreCase(stored.getEmail());
        if (!emailChanged) {
            // With several organizations, an active member's name is theirs: an admin here would rename them there.
            Member updated = persistenceDelegate.correctName(stored.id, organization, sentFirstName, sentLastName,
                    tenancyService.isSingle());
            LOG.info("Corrected the name of member {} in organization {}", updated.id, organization.getSlug());
            return updated;
        }

        if (!pending) {
            throw new ClientErrorException("The email of a member who works in the organization can only be changed "
                    + "by them", Response.Status.CONFLICT);
        }
        // Redirecting an owner's invitation hands out ownership, which is for owners only.
        requireManageOwnersIfOwnerRole(membership.getRole(), currentUser, organization);

        // Every corrected address is invited like any other, with a new id, so the answer does not tell whether it
        // belongs to an account; only a member of this organization is refused, as when inviting them.
        return replaceInvitation(organization, stored, corrected, membership.getRole(), currentUser);
    }

    /**
     * Corrects the address of a pending invitation: the corrected address is invited the usual way
     * ({@link #addMember}), with the same role and name, and the old invitation is withdrawn. The new invitation comes
     * first, so if it fails the old one stays as it was. A person with an account of their own keeps it, with its
     * address and other memberships, and only leaves this organization. A person who existed for this invitation alone
     * (see {@link PersistMemberDelegate#isOwnedByInvitation}) is deleted with it, and so is their identity provider
     * account, if nobody used it.
     */
    private Member replaceInvitation(Organization organization, Member stored, Member corrected, Role role,
            Member currentUser) {
        boolean ownedByInvitation = PersistMemberDelegate.isOwnedByInvitation(stored, organization,
                verbandManagerRepository.isManagerAnywhere(stored.id));
        String oldIdentityId = stored.getKeycloakId();

        Member invitation = new Member();
        invitation.setEmail(corrected.getEmail());
        invitation.setFirstName(corrected.getFirstName());
        invitation.setLastName(corrected.getLastName());
        Member invited = addMember(organization, invitation, role, currentUser);

        // Only while still pending: a person who started to work in the organization meanwhile stays, and the
        // inviting admin sees both in the list.
        persistenceDelegate.withdrawInvitation(stored.id, organization);
        // A person who existed for this invitation alone is gone with it now, and so goes the account made for them,
        // if nobody used it. Someone who got another membership meanwhile still points at it and keeps it.
        if (ownedByInvitation && oldIdentityId != null && memberRepository.findByKeycloakId(oldIdentityId) == null) {
            identityProvisioningService.deleteUnusedUser(oldIdentityId);
        }
        LOG.info("Withdrew the invitation of member {} into organization {} and invited member {} instead",
                stored.id, organization.getSlug(), invited.id);
        return invited;
    }

    /** The trimmed value, or the fallback if the value is missing or blank. */
    private static String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /**
     * Checked before whether the current user may hand out the role, so that the owner's role in an organization of an
     * association is refused as not assignable (400) to anyone, rather than as forbidden to an admin only.
     *
     * @throws BadRequestException
     *             if no role is given, the role is hidden, or it is the owner's and the organization belongs to an
     *             association, whose managers act as its owners instead
     */
    private void requireAssignable(Role role, Organization organization) {
        if (role == null || !role.isAssignable()) {
            throw new BadRequestException("Role " + role + " cannot be assigned");
        }
        if (role.isOwnerRole() && !tenancyService.isSingle() && organization.getVerband() != null) {
            throw new BadRequestException("An organization of an association has no owners; the association's "
                    + "managers act as its owners");
        }
    }

    /** Whether the organization belongs to an association as stored; never in a single-tenant installation. */
    private boolean belongsToVerband(Organization organization) {
        return !tenancyService.isSingle() && organizationRepository.belongsToVerband(organization);
    }

    /**
     * Keeps at least one owner. Called with the organization's row lock taken ({@link #lockAndReadRole}), which makes
     * owner changes run one after the other, so two owners who demote or remove each other at once cannot both pass:
     * the second one finds the first one's change committed and no owner left besides themselves.
     * <p>
     * An organization of an association needs no owner of its own, as the association's managers act as its owners: an
     * owner left there from before can step down or go. Whether it belongs to an association is read as stored, under
     * the same lock.
     *
     * @throws LastOwnerException
     *             if the member is the last owner of an organization without an association
     */
    private void requireAnotherOwnerLocked(Organization organization, Member leaving) {
        if (belongsToVerband(organization)) {
            return;
        }
        if (organizationRepository.countOwnersExcept(organization, leaving) == 0) {
            throw new LastOwnerException();
        }
    }

    /**
     * Takes the organization's row lock, then reads the member's role there as stored. A member whose role changes, or
     * who is about to leave or be removed, may have been made an owner, or stepped down, after they were loaded, and a
     * role read from the loaded member would miss that: the board could change an owner's role, or the last owner could
     * go. Read under the lock, it is the role the owner checks have to protect, and no role change of another request
     * can come in between.
     */
    private Optional<Role> lockAndReadRole(Organization organization, Member member) {
        organizationRepository.lockForOwnerChange(organization);
        return organizationRepository.storedRoleOf(organization, member);
    }

    /** Appointing, changing and removing an owner is for owners only, so the board cannot promote or oust anyone. */
    private void requireManageOwnersIfOwnerRole(Role role, Member currentUser, Organization organization) {
        if (role.isOwnerRole()) {
            accessService.require(currentUser, Permission.MANAGE_OWNERS, organization);
        }
    }

    /**
     * Takes a person out of an organization in hopps. Only hopps's own records change: their account at the identity
     * provider (Keycloak or Authentik) stays untouched, so they can still log in there, just no longer into this
     * organization. Their roles within the organization go with them, they are no longer the responsible person of any
     * of its bommels (also when they stay in another organization), and a member without any organization left is
     * deleted entirely, unless they manage an association.
     *
     * @param organization
     *            the current user's organization
     * @param memberId
     *            the member to remove
     * @param currentUser
     *            the member making the request, who needs {@link Permission#MANAGE_MEMBERS}, and
     *            {@link Permission#MANAGE_OWNERS} to remove an owner
     *
     * @throws ForbiddenException
     *             if the current user may not manage members, or not owners when the member is one
     * @throws NotFoundException
     *             if no member with that id belongs to the organization
     * @throws ClientErrorException
     *             (409 Conflict) if the member is the current user, as nobody removes themselves
     * @throws LastOwnerException
     *             if the member is the last owner, who stays
     * @throws RoleFromIdentityProviderException
     *             if the role comes from a group at the identity provider
     */
    @Transactional
    public void removeMember(Organization organization, long memberId, Member currentUser) {
        accessService.require(currentUser, Permission.MANAGE_MEMBERS, organization);

        Member member = memberRepository.findById(memberId);
        if (member == null || member.getRole(organization).isEmpty()) {
            throw new NotFoundException("No member " + memberId + " in organization " + organization.getSlug());
        }
        if (Objects.equals(member.id, currentUser.id)) {
            throw new ClientErrorException("Members cannot remove themselves", Response.Status.CONFLICT);
        }
        requireRoleNotFromIdentityProvider(member, organization);
        Role currentRole = lockAndReadRole(organization, member)
                .orElseThrow(() -> new NotFoundException(
                        "No member " + memberId + " in organization " + organization.getSlug()));
        requireManageOwnersIfOwnerRole(currentRole, currentUser, organization);
        if (currentRole.isOwnerRole()) {
            requireAnotherOwnerLocked(organization, member);
        }

        persistenceDelegate.removeMembership(member.id, organization);
        LOG.info("Removed member {} from organization {}", member.id, organization.getSlug());
    }

    /**
     * Lets a person leave an organization themselves. It ends the same way as {@link #removeMember}: their role there
     * and their responsibility for its bommels go, a person without any organization left is deleted (unless they
     * manage an association), and their account at the identity provider stays.
     *
     * @param currentUser
     *            the member leaving
     * @param slug
     *            the organization to leave
     *
     * @throws NotFoundException
     *             if the member has no membership in an organization with that slug, or it does not exist
     * @throws LastOwnerException
     *             if the member is the organization's last owner, who stays
     * @throws RoleFromIdentityProviderException
     *             if the role comes from a group at the identity provider
     */
    @Transactional
    public void leaveOrganization(Member currentUser, String slug) {
        Organization organization = organizationResolver.accessibleOrganizations(currentUser)
                .stream()
                .filter(accessible -> accessible.getSlug().equals(slug))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No membership in organization " + slug));
        requireRoleNotFromIdentityProvider(currentUser, organization);
        Role role = lockAndReadRole(organization, currentUser)
                .orElseThrow(() -> new NotFoundException("No membership in organization " + slug));
        if (role.isOwnerRole()) {
            requireAnotherOwnerLocked(organization, currentUser);
        }

        persistenceDelegate.removeMembership(currentUser.id, organization);
        LOG.info("Member {} left organization {}", currentUser.id, organization.getSlug());
    }
}
