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
        Verband verband = verbandService.requireManaged(caller, slug);
        return verbandManagerRepository.listWithMembers(Set.of(verband.getId()))
                .stream()
                .map(VerbandManagerResponse::of)
                .sorted(VerbandManagerResponse.BY_NAME)
                .toList();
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
        Member appointed = accountInvitations.invite(input.toMember(), new ManagerTarget(verband), caller);
        verbandAccess.forget(appointed);
        LOG.info("Member {} appointed member {} as manager of association {}", caller.id, appointed.id,
                verband.getSlug());
        return VerbandManagerResponse.of(delegate.findAppointment(verband.getId(), appointed.id));
    }

    /**
     * Ends a person's appointment for the association, also the caller's own (leaving). A person left without any
     * membership or appointment is deleted; their identity provider account stays.
     *
     * @throws jakarta.ws.rs.NotFoundException
     *             if the caller does not manage the association, or the person has no appointment for it
     * @throws LastManagerException
     *             if nobody else would manage the association
     */
    public void remove(Member caller, String slug, long memberId) {
        Verband verband = verbandService.requireManaged(caller, slug);
        delegate.removeAppointment(verband.getId(), memberId);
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
                String invitedLastName, MemberStatus status, String newIdentityId) {
            return delegate.addAppointment(memberId, invitedEmail, verband.getId(), invitedFirstName, invitedLastName,
                    status, newIdentityId);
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
