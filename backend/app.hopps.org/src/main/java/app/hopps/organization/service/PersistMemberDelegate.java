package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.NotFoundException;

@ApplicationScoped
@SuppressWarnings("java:S6813")
public class PersistMemberDelegate {

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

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
     * The membership takes the invitation's status from the member (set by the identity provider call) and the name it
     * was sent to.
     */
    @Transactional
    public void persistMember(@Valid Member member, Organization organization, Role role) {
        Organization attached = organizationRepository.findById(organization.getId());
        if (attached == null) {
            throw new NotFoundException("Organization " + organization.getId() + " no longer exists");
        }

        MemberOrganization membership = member.addOrganization(attached, role);
        // The membership remembers how the invitation went and the name it went out under.
        membership.setStatus(member.getStatus());
        membership.setInvitedFirstName(member.getFirstName());
        membership.setInvitedLastName(member.getLastName());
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
     * invitation's status, as otherwise they could set a password but never get in.
     *
     * @param memberId
     *            the person with the existing account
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
     *
     * @return the stored member, including the new membership
     *
     * @throws AlreadyMemberException
     *             if the person belongs to the organization already
     */
    @Transactional
    public Member addMembership(Long memberId, Organization organization, Role role, String invitedFirstName,
            String invitedLastName, MemberStatus status, String newIdentityId) {
        Member stored = memberRepository.findById(memberId);
        if (stored == null) {
            throw new NotFoundException("Member " + memberId + " no longer exists");
        }
        Organization attached = organizationRepository.findById(organization.getId());
        if (attached == null) {
            throw new NotFoundException("Organization " + organization.getId() + " no longer exists");
        }
        // Reading the memberships also loads them for the caller, who works with the member after this transaction.
        if (stored.membershipIn(attached).isPresent()) {
            throw new AlreadyMemberException();
        }

        if (newIdentityId != null && stored.getStatus() != MemberStatus.ACTIVE) {
            stored.setKeycloakId(newIdentityId);
            stored.setStatus(status);
        }

        MemberOrganization membership = stored.addOrganization(attached, role);
        membership.setStatus(status);
        membership.setInvitedFirstName(invitedFirstName);
        membership.setInvitedLastName(invitedLastName);
        return stored;
    }

    /**
     * Records that the notice about a new membership could not be sent. Only touches a membership that is still
     * {@link MemberStatus#INVITED}, so it never undoes a person having started to work in the organization meanwhile.
     */
    @Transactional
    public void markInvitationFailed(Long memberId, Organization organization) {
        Member stored = memberRepository.findById(memberId);
        if (stored == null) {
            return;
        }
        stored.membershipIn(organization)
                .filter(membership -> membership.getStatus() == MemberStatus.INVITED)
                .ifPresent(membership -> membership.setStatus(MemberStatus.INVITATION_FAILED));
    }

    /**
     * Writes corrected details onto the stored member: name, email, and the identity provider's user id and status from
     * a repeated invitation.
     * <p>
     * A pending invitation is listed under the name it went out to, so a name sent with the correction applies there
     * too, but only to the membership in the organization of the request: another organization's list is never touched
     * from here. Names that were not sent leave the invitation name as it is, so the account's name never shows up in
     * place of the one the person was invited under.
     *
     * @param organization
     *            the organization of the request
     * @param invitedFirstName
     *            the first name sent with the correction, or null if none was sent
     * @param invitedLastName
     *            the last name sent with the correction, or null if none was sent
     *
     * @return the stored member with the new details
     */
    @Transactional
    public Member updateMember(@Valid Member corrected, Organization organization, String invitedFirstName,
            String invitedLastName) {
        Member stored = memberRepository.findById(corrected.id);
        if (stored == null) {
            throw new NotFoundException("Member " + corrected.id + " no longer exists");
        }
        stored.setFirstName(corrected.getFirstName());
        stored.setLastName(corrected.getLastName());
        stored.membershipIn(organization)
                .filter(membership -> membership.getStatus() != MemberStatus.ACTIVE)
                .ifPresent(membership -> {
                    if (invitedFirstName != null) {
                        membership.setInvitedFirstName(invitedFirstName);
                    }
                    if (invitedLastName != null) {
                        membership.setInvitedLastName(invitedLastName);
                    }
                });
        stored.setEmail(corrected.getEmail());
        stored.setKeycloakId(corrected.getKeycloakId());
        stored.setStatus(corrected.getStatus());
        stored.setSetupLink(corrected.getSetupLink());
        return stored;
    }
}
