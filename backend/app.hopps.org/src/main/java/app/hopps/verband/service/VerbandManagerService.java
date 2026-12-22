package app.hopps.verband.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.organization.service.AccountInvitations;
import app.hopps.organization.service.InvitationTarget;
import app.hopps.organization.service.MembershipNotifier;
import app.hopps.verband.api.dto.NewManagerInput;
import app.hopps.verband.api.dto.VerbandManagerResponse;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.repository.VerbandManagerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ClientErrorException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;

/**
 * The managers of an association, as their fellow managers see and change them. Appointing follows the rules of
 * inviting into an organization ({@link AccountInvitations}): an existing account is reused and told by hopps's notice,
 * one never used gets the identity provider's invitation again, and the answer does not tell these apart. Who may do
 * this is decided by {@link VerbandService#requireManaged}: every manager of the association or of one above it.
 */
@ApplicationScoped
public class VerbandManagerService {

    private static final Logger LOG = LoggerFactory.getLogger(VerbandManagerService.class);

    @Inject
    VerbandService verbandService;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    VerbandManagerDelegate delegate;

    @Inject
    AccountInvitations accountInvitations;

    @Inject
    MembershipNotifier membershipNotifier;

    @Inject
    VerbandAccess verbandAccess;

    /**
     * The people appointed for the association itself, sorted by name; managers of the associations above it are not
     * listed, they manage it through those.
     *
     * @throws jakarta.ws.rs.NotFoundException
     *             if the caller does not manage the association, or it does not exist
     */
    public List<VerbandManagerResponse> list(Member caller, String slug) {
        return listOf(verbandService.requireManaged(caller, slug));
    }

    /**
     * Appoints a person as a manager of the association.
     *
     * @return the appointment as listed, with the name entered and the status of the email
     *
     * @throws jakarta.ws.rs.NotFoundException
     *             if the caller does not manage the association, or it does not exist
     * @throws jakarta.validation.ConstraintViolationException
     *             if a name or the email is missing or invalid
     * @throws AlreadyManagerException
     *             if the person manages the association already
     */
    public VerbandManagerResponse appoint(Member caller, String slug, NewManagerInput input) {
        Verband verband = verbandService.requireManaged(caller, slug);
        // Through support access the notice names nobody, as when appointed from the admin portal: the association
        // does not learn who of the hopps team worked in it.
        Member invitedBy = verbandService.actsAsPlatformAdmin(caller, verband) ? new Member() : caller;
        VerbandManagerResponse appointed = appointIn(verband, input, invitedBy);
        LOG.info("Member {} appointed member {} as manager of association {}", caller.id, appointed.id(),
                verband.getSlug());
        return appointed;
    }

    /**
     * Appoints a person as a manager of the association on behalf of the platform admin, who needs no hopps account:
     * the notice names nobody as the one who appointed them. Otherwise the same as {@link #appoint}.
     *
     * @throws jakarta.validation.ConstraintViolationException
     *             if a name or the email is missing or invalid
     * @throws AlreadyManagerException
     *             if the person manages the association already
     */
    public VerbandManagerResponse appointAsPlatformAdmin(Verband verband, NewManagerInput input) {
        VerbandManagerResponse appointed = appointIn(verband, input, new Member());
        LOG.info("The platform admin appointed member {} as manager of association {}", appointed.id(),
                verband.getSlug());
        return appointed;
    }

    /**
     * Ends a person's appointment for the association on behalf of the platform admin, who may also remove the last
     * manager: the association then waits for the platform admin to appoint a new one.
     *
     * @throws jakarta.ws.rs.NotFoundException
     *             if the person has no appointment for the association
     */
    public void removeAsPlatformAdmin(Verband verband, long memberId) {
        delegate.removeAppointment(verband.getId(), memberId, false);
        verbandAccess.forgetAll();
        LOG.info("The platform admin removed member {} as manager of association {}", memberId, verband.getSlug());
    }

    private VerbandManagerResponse appointIn(Verband verband, NewManagerInput input, Member invitedBy) {
        Member appointed = accountInvitations.invite(input.toMember(), new ManagerTarget(verband), invitedBy);
        verbandAccess.forget(appointed);
        return VerbandManagerResponse.of(delegate.findAppointment(verband.getId(), appointed.id));
    }

    /**
     * The people appointed for the association itself, sorted by name, without checking who asks.
     */
    public List<VerbandManagerResponse> listOf(Verband verband) {
        return verbandManagerRepository.listWithMembers(Set.of(verband.getId()))
                .stream()
                .map(VerbandManagerResponse::of)
                .sorted(VerbandManagerResponse.BY_NAME)
                .toList();
    }

    /**
     * Ends a person's appointment for the association, also the caller's own (leaving). A person left without any
     * membership or appointment is deleted, and with them the identity provider account hopps created for them.
     *
     * @throws jakarta.ws.rs.NotFoundException
     *             if the caller does not manage the association, or the person has no appointment for it
     * @throws LastManagerException
     *             if nobody else would manage the association
     */
    public void remove(Member caller, String slug, long memberId) {
        Verband verband = verbandService.requireManaged(caller, slug);
        delegate.removeAppointment(verband.getId(), memberId, true);
        // The removed person may be the caller, and with them what they reach.
        verbandAccess.forgetAll();
        LOG.info("Member {} removed member {} as manager of association {}", caller.id, memberId, verband.getSlug());
    }

    /** An appointment as manager of the association, as the target of an invitation. */
    private final class ManagerTarget implements InvitationTarget {

        private final Verband verband;

        ManagerTarget(Verband verband) {
            this.verband = verband;
        }

        @Override
        public String describe() {
            return "association " + verband.getSlug();
        }

        @Override
        public boolean heldBy(Member existing) {
            return verbandManagerRepository.findAppointment(verband.getId(), existing.id).isPresent();
        }

        @Override
        public ClientErrorException alreadyHeld() {
            return new AlreadyManagerException();
        }

        /** Associations exist on installations with several organizations only, where no link is handed out. */
        @Override
        public boolean mayHandOutSetupLink() {
            return false;
        }

        @Override
        public void persistNewPerson(Member member, boolean accountCreated) {
            delegate.persistNewManager(member, verband.getId(), accountCreated);
        }

        @Override
        public Member addToExistingPerson(Long memberId, String invitedEmail, String invitedFirstName,
                String invitedLastName, MemberStatus status, String newIdentityId, boolean newAccountCreated) {
            return delegate.addAppointment(memberId, invitedEmail, verband.getId(), invitedFirstName, invitedLastName,
                    status, newIdentityId, newAccountCreated);
        }

        @Override
        public boolean sendNotice(Member invited, Member invitedBy) {
            return membershipNotifier.notifyAppointedManager(invited, verband, invitedBy);
        }

        @Override
        public void markNoticeFailed(Member invited) {
            delegate.markInvitationFailed(verband.getId(), invited.id);
        }
    }
}
