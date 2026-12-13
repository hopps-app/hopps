package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.shared.tenancy.TenancyService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Set;

/**
 * Invites a person by email into something: a membership in an organization or an appointment as an association manager
 * ({@link InvitationTarget}). The rules are the same for both:
 * <ul>
 * <li>Someone new gets an account at the identity provider, which emails them the invitation.</li>
 * <li>Someone who already has a hopps account keeps it: they get the access right away and a notice from hopps
 * itself.</li>
 * <li>Someone with an account they never used gets the identity provider's set-password invitation again.</li>
 * </ul>
 * The inviting person cannot tell these apart: the access is listed with the entered name and the status of the email
 * either way. Only a person who holds the access already is answered differently.
 * <p>
 * Calls to the identity provider and emails happen outside of the transactions that write the access, so a provider
 * that is down fails the request before anything is written, and an account created for a request that then fails is
 * removed again while unused.
 */
@ApplicationScoped
public class AccountInvitations {

    private static final Logger LOG = LoggerFactory.getLogger(AccountInvitations.class);

    @Inject
    Validator validator;

    @Inject
    MemberRepository memberRepository;

    @Inject
    IdentityProvisioningService identityProvisioningService;

    @Inject
    TenancyService tenancyService;

    @ConfigProperty(name = "app.hopps.org.auth.member-role")
    String memberRoleName;

    /**
     * Invites the person into the target.
     *
     * @param invitation
     *            the person as entered: name and (normalized) email, not yet persisted and without an identity id
     * @param target
     *            what the invitation gives them
     * @param invitedBy
     *            the member inviting, named in a notice
     *
     * @return the stored person, whose new access says whether the email went out ({@link MemberStatus#INVITED}) or not
     *         ({@link MemberStatus#INVITATION_FAILED})
     *
     * @throws ConstraintViolationException
     *             if the person is missing required fields
     * @throws jakarta.ws.rs.ClientErrorException
     *             {@link InvitationTarget#alreadyHeld()} if the person holds the access already
     * @throws jakarta.ws.rs.WebApplicationException
     *             if the identity provider account cannot be provisioned
     */
    public Member invite(Member invitation, InvitationTarget target, Member invitedBy) {
        Set<ConstraintViolation<Member>> violations = validator.validate(invitation);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        // the email is unique across all members, in any capitalization: an existing one is the same person, who keeps
        // their account
        Member existing = memberRepository.findByEmailIgnoreCase(invitation.getEmail());
        if (existing != null) {
            return addExistingAccount(existing, invitation, target, invitedBy);
        }

        // provision the identity provider account and send the invitation, deliberately before and outside of the
        // transaction
        InvitationResult result = identityProvisioningService.inviteMember(invitation, memberRoleName);
        withholdSetupLink(invitation, target);

        invitation.setAccountCreatedByHopps(result.accountCreated());
        try {
            target.persistNewPerson(invitation, result.accountCreated());
        } catch (RuntimeException e) {
            // Undo the invitation so a failed request does not leave an account behind that nothing points at. Only
            // an account we created ourselves may go — a linked, pre-existing one belongs to someone else.
            if (result.accountCreated()) {
                LOG.warn("Persisting the invitation into {} failed, removing the identity provider account again",
                        target.describe());
                // Only while unused: a concurrent invitation may have linked it to someone who set a password since.
                identityProvisioningService.deleteUnusedUser(invitation.getKeycloakId());
            }
            throw e;
        }
        if (result.noticeNeeded()) {
            notifyOrMarkFailed(invitation, target, invitedBy);
        }
        return invitation;
    }

    /**
     * Adds a person who already has a hopps account. Their account stays untouched, the access is written under the
     * entered name, and hopps tells them by email. If that email cannot be sent, the access is
     * {@link MemberStatus#INVITATION_FAILED}, just like a failed invitation of a new account.
     * <p>
     * A person who has never logged in has no password yet, so a notice to sign in as usual would not help them. They
     * get the identity provider's invitation again instead.
     */
    private Member addExistingAccount(Member existing, Member invitation, InvitationTarget target, Member invitedBy) {
        if (target.heldBy(existing)) {
            throw target.alreadyHeld();
        }
        if (existing.getStatus() != MemberStatus.ACTIVE) {
            return reinviteUnusedAccount(existing, invitation, target, invitedBy);
        }

        Member added = target.addToExistingPerson(existing.id, existing.getEmail(), invitation.getFirstName(),
                invitation.getLastName(), MemberStatus.INVITED, null, false);
        notifyOrMarkFailed(added, target, invitedBy);

        LOG.info("Added existing member {} to {}", added.id, target.describe());
        return added;
    }

    /**
     * Sends hopps's own notice to a person who can log in already, deliberately after and outside of the transaction,
     * like the identity provider's invitation. If it cannot be sent, the access is
     * {@link MemberStatus#INVITATION_FAILED}, in the database and on the member returned.
     */
    private void notifyOrMarkFailed(Member added, InvitationTarget target, Member invitedBy) {
        if (!target.sendNotice(added, invitedBy)) {
            target.markNoticeFailed(added);
        }
    }

    /**
     * Sends the set-password invitation again to an account that was invited before but never used, then writes the
     * access with the invitation's outcome. Like a new invitation, the identity provider is called first and outside of
     * the transaction, so a provider that is down fails the request the same way. The provider works on a stand-in, so
     * the stored account only changes where it has to: a person without a usable identity provider account (none yet,
     * as for members from before accounts were provisioned, or deleted there) is linked to the one the invitation
     * created. Only such a newly created account is deleted again if persisting fails, and only while it is unused, so
     * an account a concurrent request linked and its person already set a password for stays.
     * <p>
     * If the provider linked an account the person signs in with already (at Authentik, used for other applications)
     * and sent nothing, hopps sends its notice instead, as for a person who works in hopps already.
     */
    private Member reinviteUnusedAccount(Member existing, Member invitation, InvitationTarget target,
            Member invitedBy) {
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
        // elsewhere, and the link would let this inviter log in as them. Without the provider's email the invitation
        // failed, just like a notice that could not be sent.
        MemberStatus status = standIn.getSetupLink() != null ? MemberStatus.INVITATION_FAILED : standIn.getStatus();

        Member added;
        try {
            added = target.addToExistingPerson(existing.id, existing.getEmail(), invitation.getFirstName(),
                    invitation.getLastName(), status, newIdentityId, userCreated);
        } catch (RuntimeException e) {
            if (userCreated) {
                LOG.warn("Persisting the invitation of member {} failed, removing the identity provider account again",
                        existing.id);
                identityProvisioningService.deleteUnusedUser(standIn.getKeycloakId());
            }
            throw e;
        }
        if (result.noticeNeeded()) {
            notifyOrMarkFailed(added, target, invitedBy);
        }

        LOG.info("Added member {} who never logged in to {}, invitation sent again with status {}", added.id,
                target.describe(), status);
        return added;
    }

    /**
     * A set-password link from the identity provider (Authentik without a mail server) goes to the inviting person only
     * when the installation has a single organization and the target allows it. With several, someone holding the link
     * of an account that later joins another organization, or is linked to a person who belongs to one, could log in
     * there as them. So the link is dropped, and the invitation counts as failed: nothing reached the person.
     */
    private void withholdSetupLink(Member invited, InvitationTarget target) {
        if (invited.getSetupLink() != null && (!tenancyService.isSingle() || !target.mayHandOutSetupLink())) {
            invited.setSetupLink(null);
            invited.setStatus(MemberStatus.INVITATION_FAILED);
        }
    }
}
