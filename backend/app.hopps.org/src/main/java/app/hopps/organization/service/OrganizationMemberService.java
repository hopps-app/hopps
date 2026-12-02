package app.hopps.organization.service;

import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Permission;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.model.MemberUpdateInput;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.security.AccessService;
import app.hopps.shared.validation.NonUniqueConstraintViolation;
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

import java.util.Locale;
import java.util.Objects;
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
    BommelRepository bommelRepository;

    @Inject
    AccessService accessService;

    @Inject
    MembershipNotifier membershipNotifier;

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
        boolean userCreated = identityProvisioningService.inviteMember(member, memberRoleName);

        try {
            persistenceDelegate.persistMember(member, organization, role);
        } catch (RuntimeException e) {
            // Undo the invitation so a failed request does not leave an account behind that nothing points at. Only
            // an account we created ourselves may go — a linked, pre-existing one belongs to someone else.
            if (userCreated) {
                LOG.warn("Persisting member {} failed, removing the identity provider account again",
                        member.getEmail());
                identityProvisioningService.deleteUser(member.getKeycloakId());
            }
            throw e;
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
            return reinviteUnusedAccount(organization, existing, invitation, role);
        }

        Member added = persistenceDelegate.addMembership(existing.id, organization, role,
                invitation.getFirstName(), invitation.getLastName(), MemberStatus.INVITED, null);

        // Deliberately after and outside of the transaction, like the identity provider's invitation.
        if (!membershipNotifier.notifyAddedToOrganization(added, organization, role, currentUser)) {
            persistenceDelegate.markInvitationFailed(added.id, organization);
            added.membershipIn(organization)
                    .ifPresent(membership -> membership.setStatus(MemberStatus.INVITATION_FAILED));
        }

        LOG.info("Added existing member {} to organization {} as {}", added.id, organization.getSlug(), role);
        return added;
    }

    /**
     * Sends the set-password invitation again to an account that was invited before but never used, then writes the
     * membership with the invitation's outcome. Like a new invitation, the identity provider is called first and
     * outside of the transaction, so a provider that is down fails the request the same way. The provider works on a
     * stand-in, so the stored account only changes where it has to: a person without a usable identity provider account
     * (none yet, as for members from before accounts were provisioned, or deleted there) is linked to the one the
     * invitation created. Only such a newly created account is deleted again if persisting fails, and only while it is
     * unused, so an account a concurrent request linked and its person already set a password for stays.
     */
    private Member reinviteUnusedAccount(Organization organization, Member existing, Member invitation, Role role) {
        Member standIn = new Member();
        standIn.setEmail(existing.getEmail());
        standIn.setFirstName(invitation.getFirstName());
        standIn.setLastName(invitation.getLastName());
        boolean userCreated = identityProvisioningService.inviteMember(standIn, memberRoleName);
        String newIdentityId = Objects.equals(standIn.getKeycloakId(), existing.getKeycloakId())
                ? null
                : standIn.getKeycloakId();
        if (newIdentityId != null) {
            LOG.info("Member {} had no usable identity provider account, linking them to {}", existing.id,
                    newIdentityId);
        }

        Member added;
        try {
            added = persistenceDelegate.addMembership(existing.id, organization, role, invitation.getFirstName(),
                    invitation.getLastName(), standIn.getStatus(), newIdentityId);
        } catch (RuntimeException e) {
            if (userCreated) {
                LOG.warn("Persisting the membership of member {} failed, removing the identity provider account again",
                        existing.id);
                identityProvisioningService.deleteUnusedUser(standIn.getKeycloakId());
            }
            throw e;
        }
        // Only ever an account nobody has used, like a new one, so the inviting admin may pass the link on.
        added.setSetupLink(standIn.getSetupLink());

        LOG.info("Added member {} who never logged in to organization {} as {}, invitation sent again with status {}",
                added.id, organization.getSlug(), role, standIn.getStatus());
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
     *             (409 Conflict) if the member is the current user, as nobody changes their own role, or the last
     *             owner, who stays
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
        Role currentRole = member.getRole(organization).orElseThrow();
        requireManageOwnersIfOwnerRole(currentRole, currentUser, organization);
        if (currentRole.isOwnerRole() && !role.isOwnerRole()) {
            requireAnotherOwner(organization, member);
        }

        member.changeRole(organization, role);
        LOG.info("Changed role of member {} in organization {} to {}", member.getEmail(), organization.getSlug(),
                role);
        return member;
    }

    /**
     * Corrects a member's name and, while their invitation is pending, their email address. A new address gets the
     * invitation again, and the account for the old address is deleted if it was never used.
     *
     * @param organization
     *            the current user's organization
     * @param memberId
     *            the member to correct
     * @param input
     *            the corrected details; fields left out keep their value
     * @param currentUser
     *            the member making the request, who needs {@link Permission#MANAGE_MEMBERS}
     *
     * @return the member with the corrected details
     *
     * @throws ForbiddenException
     *             if the current user may not manage members
     * @throws NotFoundException
     *             if no member with that id belongs to the organization
     * @throws ConstraintViolationException
     *             if a name is blank or the email is invalid
     * @throws ClientErrorException
     *             (409 Conflict) if the email of a member who has logged in would change
     * @throws NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if another member already has the new email
     */
    public Member updateMember(Organization organization, long memberId, MemberUpdateInput input,
            Member currentUser) {
        accessService.require(currentUser, Permission.MANAGE_MEMBERS, organization);

        Member stored = memberRepository.findById(memberId);
        if (stored == null || stored.getRole(organization).isEmpty()) {
            throw new NotFoundException("No member " + memberId + " in organization " + organization.getSlug());
        }

        Member corrected = new Member();
        corrected.id = stored.id;
        corrected.setFirstName(valueOr(input.firstName(), stored.getFirstName()));
        corrected.setLastName(valueOr(input.lastName(), stored.getLastName()));
        String sentEmail = valueOr(input.email(), null);
        corrected.setEmail(sentEmail == null ? stored.getEmail() : sentEmail.toLowerCase(Locale.ROOT));
        corrected.setKeycloakId(stored.getKeycloakId());
        corrected.setStatus(stored.getStatus());
        // Only names actually sent correct the invitation name of the membership in this organization.
        String sentFirstName = valueOr(input.firstName(), null);
        String sentLastName = valueOr(input.lastName(), null);

        Set<ConstraintViolation<Member>> violations = validator.validate(corrected);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        boolean emailChanged = !corrected.getEmail().equalsIgnoreCase(stored.getEmail());
        if (!emailChanged) {
            Member updated = persistenceDelegate.updateMember(corrected, organization, sentFirstName, sentLastName);
            LOG.info("Corrected the name of member {} in organization {}", updated.getEmail(), organization.getSlug());
            return updated;
        }

        if (stored.getStatus() == MemberStatus.ACTIVE) {
            throw new ClientErrorException("The email of a member who has logged in can only be changed by them",
                    Response.Status.CONFLICT);
        }
        if (memberRepository.findByEmailIgnoreCase(corrected.getEmail()) != null) {
            throw new NonUniqueConstraintViolation.NonUniqueConstraintViolationException(
                    Set.of(new NonUniqueConstraintViolation("email", corrected)));
        }

        // The invitation moves to the new address, deliberately before and outside of the transaction.
        String oldIdentityId = stored.getKeycloakId();
        boolean userCreated = identityProvisioningService.inviteMember(corrected, memberRoleName);

        Member updated;
        try {
            updated = persistenceDelegate.updateMember(corrected, organization, sentFirstName, sentLastName);
        } catch (RuntimeException e) {
            if (userCreated) {
                identityProvisioningService.deleteUser(corrected.getKeycloakId());
            }
            throw e;
        }

        if (oldIdentityId != null && !oldIdentityId.equals(updated.getKeycloakId())
                && memberRepository.findByKeycloakId(oldIdentityId) == null) {
            identityProvisioningService.deleteUnusedUser(oldIdentityId);
        }
        LOG.info("Moved the invitation of member {} in organization {} to {}, status {}", stored.getEmail(),
                organization.getSlug(), updated.getEmail(), updated.getStatus());
        return updated;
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
     * Keeps at least one owner. Taking the organization's row lock first makes owner changes run one after the other,
     * so two owners who demote or remove each other at once cannot both pass: the second one finds the first one's
     * change committed and no owner left besides themselves.
     */
    private void requireAnotherOwner(Organization organization, Member leaving) {
        organizationRepository.lockForOwnerChange(organization);
        if (organizationRepository.countOwnersExcept(organization, leaving) == 0) {
            throw new ClientErrorException("The last owner cannot be demoted or removed", Response.Status.CONFLICT);
        }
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
     *             (409 Conflict) if the member is the current user, as nobody removes themselves, or the last owner,
     *             who stays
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
        Role currentRole = member.getRole(organization).orElseThrow();
        requireManageOwnersIfOwnerRole(currentRole, currentUser, organization);
        if (currentRole.isOwnerRole()) {
            requireAnotherOwner(organization, member);
        }

        // A former member is no longer responsible for any bommel of the organization, even if they stay in another.
        bommelRepository.clearResponsibleMember(member, organization);
        // Role lives on the same membership row, so removing it takes the role with it.
        member.removeOrganization(organization);

        if (member.getOrganizations().isEmpty()) {
            // Safety net for bommels outside their organizations (stored before body ids were checked).
            bommelRepository.update("responsibleMember = null where responsibleMember = ?1", member);
            memberRepository.delete(member);
        }
        LOG.info("Removed member {} from organization {}", member.getEmail(), organization.getSlug());
    }
}
