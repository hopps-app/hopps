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
import org.eclipse.microprofile.config.inject.ConfigProperty;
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

    @ConfigProperty(name = "app.hopps.org.auth.member-role")
    String memberRoleName;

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
        requireAssignable(role);
        requireManageOwnersIfOwnerRole(role, currentUser, organization);

        LOG.info("Adding member {} to organization {}", member.getEmail(), organization.getSlug());

        // validate constraints using Jakarta Bean Validation
        Set<ConstraintViolation<Member>> violations = validator.validate(member);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        // the email is unique across all members, in any capitalization: an existing one is the same person, who keeps
        // their account
        Member existing = memberRepository.findByEmailIgnoreCase(member.getEmail());
        if (existing != null) {
            return addExistingAccount(organization, existing, member, role, currentUser);
        }

        // provision the identity provider account and send the invitation, deliberately before and outside of the
        // transaction
        InvitationResult invitation = identityProvisioningService.inviteMember(member, memberRoleName);
        withholdSetupLinkUnlessSingleOrganization(member);

        try {
            persistenceDelegate.persistMember(member, organization, role, invitation.accountCreated());
        } catch (RuntimeException e) {
            // Undo the invitation so a failed request does not leave an account behind that nothing points at. Only
            // an account we created ourselves may go — a linked, pre-existing one belongs to someone else.
            if (invitation.accountCreated()) {
                LOG.warn("Persisting member {} failed, removing the identity provider account again",
                        member.getEmail());
                // Only while unused: a concurrent invitation may have linked it to someone who set a password since.
                identityProvisioningService.deleteUnusedUser(member.getKeycloakId());
            }
            throw e;
        }
        if (invitation.noticeNeeded()) {
            notifyOrMarkFailed(member, organization, role, currentUser);
        }

        LOG.info("Added member {} to organization {} as {} with status {}", member.getEmail(),
                organization.getSlug(), role, member.getStatus());
        return member;
    }

    /**
     * Adds a person who already has a hopps account. Their account stays untouched, the membership is written under the
     * entered name, and hopps tells them by email. If that email cannot be sent, the membership is
     * {@link MemberStatus#INVITATION_FAILED}, just like a failed invitation of a new account.
     * <p>
     * A person who has never logged in has no password yet, so a notice to sign in as usual would not help them. They
     * get the identity provider's invitation again instead.
     */
    private Member addExistingAccount(Organization organization, Member existing, Member invitation, Role role,
            Member currentUser) {
        if (existing.membershipIn(organization).isPresent()) {
            throw new AlreadyMemberException();
        }
        if (existing.getStatus() != MemberStatus.ACTIVE) {
            return reinviteUnusedAccount(organization, existing, invitation, role, currentUser);
        }

        Member added = persistenceDelegate.addMembership(existing.id, existing.getEmail(), organization, role,
                invitation.getFirstName(), invitation.getLastName(), MemberStatus.INVITED, null);
        notifyOrMarkFailed(added, organization, role, currentUser);

        LOG.info("Added existing member {} to organization {} as {}", added.id, organization.getSlug(), role);
        return added;
    }

    /**
     * Sends hopps's own notice about a new membership to a person who can log in already, deliberately after and
     * outside of the transaction, like the identity provider's invitation. If it cannot be sent, the membership is
     * {@link MemberStatus#INVITATION_FAILED}, in the database and on the member returned.
     */
    private void notifyOrMarkFailed(Member added, Organization organization, Role role, Member currentUser) {
        if (!membershipNotifier.notifyAddedToOrganization(added, organization, role, currentUser)) {
            persistenceDelegate.markInvitationFailed(added.id, organization);
            added.membershipIn(organization)
                    .ifPresent(membership -> membership.setStatus(MemberStatus.INVITATION_FAILED));
        }
    }

    /**
     * Sends the set-password invitation again to an account that was invited before but never used, then writes the
     * membership with the invitation's outcome. Like a new invitation, the identity provider is called first and
     * outside of the transaction, so a provider that is down fails the request the same way. The provider works on a
     * stand-in, so the stored account only changes where it has to: a person without a usable identity provider account
     * (none yet, as for members from before accounts were provisioned, or deleted there) is linked to the one the
     * invitation created. Only such a newly created account is deleted again if persisting fails, and only while it is
     * unused, so an account a concurrent request linked and its person already set a password for stays.
     * <p>
     * If the provider linked an account the person signs in with already (at Authentik, used for other applications)
     * and sent nothing, hopps sends its notice instead, as for a person who works in another organization.
     */
    private Member reinviteUnusedAccount(Organization organization, Member existing, Member invitation, Role role,
            Member currentUser) {
        Member standIn = new Member();
        standIn.setEmail(existing.getEmail());
        standIn.setFirstName(invitation.getFirstName());
        standIn.setLastName(invitation.getLastName());
        InvitationResult result = identityProvisioningService.inviteMember(standIn, memberRoleName);
        boolean userCreated = result.accountCreated();
        String newIdentityId = Objects.equals(standIn.getKeycloakId(), existing.getKeycloakId())
                ? null
                : standIn.getKeycloakId();
        if (newIdentityId != null) {
            LOG.info("Member {} had no usable identity provider account, linking them to {}", existing.id,
                    newIdentityId);
        }

        // A set-password link is never handed out here: the account may get linked to a person who is invited
        // elsewhere, and the link would let this organization's admin log in as them. Without the provider's email
        // the invitation failed, just like a notice that could not be sent.
        MemberStatus status = standIn.getSetupLink() != null ? MemberStatus.INVITATION_FAILED : standIn.getStatus();

        Member added;
        try {
            added = persistenceDelegate.addMembership(existing.id, existing.getEmail(), organization, role,
                    invitation.getFirstName(), invitation.getLastName(), status, newIdentityId);
        } catch (RuntimeException e) {
            if (userCreated) {
                LOG.warn("Persisting the membership of member {} failed, removing the identity provider account again",
                        existing.id);
                identityProvisioningService.deleteUnusedUser(standIn.getKeycloakId());
            }
            throw e;
        }
        if (result.noticeNeeded()) {
            notifyOrMarkFailed(added, organization, role, currentUser);
        }

        LOG.info("Added member {} who never logged in to organization {} as {}, invitation sent again with status {}",
                added.id, organization.getSlug(), role, status);
        return added;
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
     */
    @Transactional
    public Member changeRole(Organization organization, long memberId, Role role, Member currentUser) {
        accessService.require(currentUser, Permission.MANAGE_ROLES, organization);
        requireAssignable(role);
        requireManageOwnersIfOwnerRole(role, currentUser, organization);

        Member member = memberRepository.findById(memberId);
        if (member == null || member.getRole(organization).isEmpty()) {
            throw new NotFoundException("No member " + memberId + " in organization " + organization.getSlug());
        }
        if (Objects.equals(member.id, currentUser.id)) {
            throw new ClientErrorException("Members cannot change their own role", Response.Status.CONFLICT);
        }
        // The role as stored under the lock: one read before would miss someone made an owner meanwhile, and let the
        // board change an owner's role.
        Role currentRole = lockAndReadRole(organization, member)
                .orElseThrow(() -> new NotFoundException(
                        "No member " + memberId + " in organization " + organization.getSlug()));
        requireManageOwnersIfOwnerRole(currentRole, currentUser, organization);
        if (currentRole.isOwnerRole() && !role.isOwnerRole()) {
            requireAnotherOwnerLocked(organization, member);
        }

        member.changeRole(organization, role);
        LOG.info("Changed role of member {} in organization {} to {}", member.getEmail(), organization.getSlug(),
                role);
        return member;
    }

    /**
     * Corrects a member's name and, while their invitation into the organization is pending, their email address.
     * <p>
     * A pending invitation never changes the person behind it: a corrected name goes to the name the invitation went
     * out under, and a corrected address never takes the person's account along. Only a person who exists for this
     * invitation alone (their only membership, an identity provider account the invitation created, never logged in) is
     * corrected in place: their name too, and a new address nobody uses yet moves them along, with the account for the
     * old address deleted if it was never used. Anyone else, a person with another membership or an account from
     * before, and also anyone whose address is corrected to one that belongs to a person already, is taken out of the
     * organization, and the new address is invited like any other ({@link #addMember}), which is what is returned then.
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

        // An address that belongs to a person already is invited like any other, so the answer does not tell whether
        // it does; only a member of this organization is refused, as when inviting them.
        boolean addressTaken = memberRepository.findByEmailIgnoreCase(corrected.getEmail()) != null;
        if (!addressTaken && PersistMemberDelegate.isOwnedByInvitation(stored, organization)) {
            return moveInvitation(organization, stored, corrected, sentFirstName, sentLastName, membership.getRole(),
                    currentUser);
        }
        return replaceInvitation(organization, stored, corrected, membership.getRole(), currentUser);
    }

    /**
     * Moves the invitation of a person who exists for it alone to the corrected address. The identity provider is
     * called first and outside of the transaction; the person and their account for the old address go with the
     * invitation, and that account is deleted if nobody used it. If the provider linked an account the person at the
     * new address signs in with already and sent nothing, hopps sends its notice.
     */
    private Member moveInvitation(Organization organization, Member stored, Member corrected, String sentFirstName,
            String sentLastName, Role role, Member currentUser) {
        String oldIdentityId = stored.getKeycloakId();
        InvitationResult result = identityProvisioningService.inviteMember(corrected, memberRoleName);
        boolean userCreated = result.accountCreated();
        withholdSetupLinkUnlessSingleOrganization(corrected);

        Member updated;
        try {
            updated = persistenceDelegate.moveInvitation(corrected, organization, sentFirstName, sentLastName,
                    userCreated);
        } catch (RuntimeException e) {
            if (userCreated) {
                identityProvisioningService.deleteUnusedUser(corrected.getKeycloakId());
            }
            throw e;
        }

        if (oldIdentityId != null && !oldIdentityId.equals(updated.getKeycloakId())
                && memberRepository.findByKeycloakId(oldIdentityId) == null) {
            identityProvisioningService.deleteUnusedUser(oldIdentityId);
        }
        if (result.noticeNeeded()) {
            notifyOrMarkFailed(updated, organization, role, currentUser);
        }
        LOG.info("Moved the invitation of member {} in organization {} to a corrected address, status {}",
                updated.id, organization.getSlug(), updated.getStatus());
        return updated;
    }

    /**
     * Corrects the address of an invitation to a person who has an account of their own: they keep it, with its address
     * and other memberships, and leave this organization, while the corrected address is invited the usual way, with
     * the same role and name. The new invitation comes first, so if it fails the old one stays as it was.
     */
    private Member replaceInvitation(Organization organization, Member stored, Member corrected, Role role,
            Member currentUser) {
        boolean ownedByInvitation = PersistMemberDelegate.isOwnedByInvitation(stored, organization);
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

    /**
     * A set-password link from the identity provider (Authentik without a mail server) goes to the inviting admin only
     * when the installation has a single organization. With several, an admin holding the link of an account that later
     * joins another organization, or is linked to a person who belongs to one, could log in there as them. So the link
     * is dropped, and the invitation counts as failed: nothing reached the person.
     */
    private void withholdSetupLinkUnlessSingleOrganization(Member invited) {
        if (invited.getSetupLink() != null && !tenancyService.isSingle()) {
            invited.setSetupLink(null);
            invited.setStatus(MemberStatus.INVITATION_FAILED);
        }
    }

    /** The trimmed value, or the fallback if the value is missing or blank. */
    private static String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static void requireAssignable(Role role) {
        if (role == null || !role.isAssignable()) {
            throw new BadRequestException("Role " + role + " cannot be assigned");
        }
    }

    /**
     * Keeps at least one owner. Called with the organization's row lock taken ({@link #lockAndReadRole}), which makes
     * owner changes run one after the other, so two owners who demote or remove each other at once cannot both pass:
     * the second one finds the first one's change committed and no owner left besides themselves.
     *
     * @throws LastOwnerException
     *             if the member is the organization's last owner
     */
    private void requireAnotherOwnerLocked(Organization organization, Member leaving) {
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
     * deleted entirely.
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
        Role currentRole = lockAndReadRole(organization, member)
                .orElseThrow(() -> new NotFoundException(
                        "No member " + memberId + " in organization " + organization.getSlug()));
        requireManageOwnersIfOwnerRole(currentRole, currentUser, organization);
        if (currentRole.isOwnerRole()) {
            requireAnotherOwnerLocked(organization, member);
        }

        persistenceDelegate.removeMembership(member.id, organization);
        LOG.info("Removed member {} from organization {}", member.getEmail(), organization.getSlug());
    }

    /**
     * Lets a person leave an organization themselves. It ends the same way as {@link #removeMember}: their role there
     * and their responsibility for its bommels go, a person without any organization left is deleted, and their account
     * at the identity provider stays.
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
     */
    @Transactional
    public void leaveOrganization(Member currentUser, String slug) {
        Organization organization = organizationResolver.accessibleOrganizations(currentUser)
                .stream()
                .filter(accessible -> accessible.getSlug().equals(slug))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No membership in organization " + slug));
        Role role = lockAndReadRole(organization, currentUser)
                .orElseThrow(() -> new NotFoundException("No membership in organization " + slug));
        if (role.isOwnerRole()) {
            requireAnotherOwnerLocked(organization, currentUser);
        }

        persistenceDelegate.removeMembership(currentUser.id, organization);
        LOG.info("Member {} left organization {}", currentUser.id, organization.getSlug());
    }
}
