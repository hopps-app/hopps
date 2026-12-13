package app.hopps.member.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.service.IdentityProvisioningService;
import app.hopps.shared.retention.RetentionConfig;
import app.hopps.shared.retention.RetentionResult;
import app.hopps.shared.retention.RetentionTask;
import app.hopps.verband.repository.VerbandManagerRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Lets invitations into an organization expire that are pending ({@link MemberStatus#INVITED} or
 * {@link MemberStatus#INVITATION_FAILED}) for longer than {@link RetentionConfig#invitations()}, counted from when they
 * were sent. An expired invitation stays in the member list as {@link MemberStatus#EXPIRED}, gives no access, and can
 * be sent again.
 * <p>
 * The identity provider account of the invited person is deleted as well, but only if hopps created it, the person has
 * never logged in, has no membership or association appointment left besides expired invitations, and the identity
 * provider confirms the account was never used ({@link IdentityProvisioningService#deleteUnusedUser}). The person stays
 * in hopps without an account, so inviting them again creates a new one. A deletion that fails (the identity provider
 * is down) is tried again in the next runs, as long as the person has nothing but expired invitations.
 * <p>
 * Each person is checked, their account deleted and unlinked under a lock on their row, so an invitation that reaches
 * them meanwhile either comes first and keeps the account, or finds it gone and is refused as changed
 * ({@link app.hopps.organization.service.PersistMemberDelegate#takeOverInvitedAccount}).
 */
@ApplicationScoped
public class InvitationRetention implements RetentionTask {

    private static final Logger LOG = LoggerFactory.getLogger(InvitationRetention.class);

    private static final List<MemberStatus> PENDING = List.of(MemberStatus.INVITED, MemberStatus.INVITATION_FAILED);

    @Inject
    RetentionConfig retentionConfig;

    @Inject
    MemberRepository memberRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    IdentityProvisioningService identityProvisioningService;

    @Override
    public String name() {
        return "invitations";
    }

    @Override
    public Optional<RetentionResult> prune(Instant now) {
        return retentionConfig.invitations().map(period -> {
            Instant cutoff = now.minus(period);
            int expired = QuarkusTransaction.requiringNew().call(() -> expire(cutoff));
            List<Long> candidates = QuarkusTransaction.requiringNew().call(this::withAccountAndOnlyExpired);
            for (Long memberId : candidates) {
                deleteUnusedAccount(memberId);
            }
            return new RetentionResult(expired, cutoff);
        });
    }

    /**
     * The persons who still have an account hopps created, have never logged in, and have nothing in hopps but expired
     * invitations: the ones whose invitation expired in this run, and those whose account could not be deleted in an
     * earlier one.
     */
    private List<Long> withAccountAndOnlyExpired() {
        return memberRepository.getEntityManager()
                .createQuery("select m.id from Member m"
                        + " where m.accountCreatedByHopps = true and m.keycloakId is not null and m.status <> :active"
                        + " and exists (select 1 from MemberOrganization mo where mo.member = m and mo.status = :expired)"
                        + " and not exists (select 1 from MemberOrganization mo"
                        + " where mo.member = m and mo.status <> :expired)", Long.class)
                .setParameter("active", MemberStatus.ACTIVE)
                .setParameter("expired", MemberStatus.EXPIRED)
                .getResultList();
    }

    /**
     * Sets the invitations sent before the cutoff to {@link MemberStatus#EXPIRED}. One conditional update, so an
     * invitation the person took up meanwhile ({@link MemberStatus#ACTIVE}) stays as it is.
     *
     * @return how many invitations expired
     */
    private int expire(Instant cutoff) {
        return memberRepository.getEntityManager()
                .createQuery("update MemberOrganization mo set mo.status = :expired"
                        + " where mo.status in :pending and mo.invitedAt < :cutoff")
                .setParameter("expired", MemberStatus.EXPIRED)
                .setParameter("pending", PENDING)
                .setParameter("cutoff", cutoff)
                .executeUpdate();
    }

    private void deleteUnusedAccount(Long memberId) {
        try {
            boolean deleted = QuarkusTransaction.requiringNew().call(() -> deleteLocked(memberId));
            if (deleted) {
                LOG.info("Deleted the unused identity provider account of member {} after their invitation expired",
                        memberId);
            }
        } catch (RuntimeException e) {
            LOG.warn("Could not delete the identity provider account of member {} after their invitation expired",
                    memberId, e);
        }
    }

    /**
     * Deletes the person's identity provider account and unlinks it, if hopps may: hopps created it, the person has
     * never logged in, has no access left (no membership besides expired invitations, no appointment), and the identity
     * provider confirms the account was never used. Decided and done with the person's row locked; needs a transaction.
     *
     * @return whether the account was deleted
     */
    private boolean deleteLocked(Long memberId) {
        Member member = memberRepository.findById(memberId, LockModeType.PESSIMISTIC_WRITE);
        if (member == null || member.getKeycloakId() == null || !member.isAccountCreatedByHopps()
                || member.getStatus() == MemberStatus.ACTIVE || !member.getMemberships().isEmpty()
                || verbandManagerRepository.isManagerAnywhere(memberId)) {
            return false;
        }
        if (!identityProvisioningService.deleteUnusedUser(member.getKeycloakId())) {
            return false;
        }
        member.setKeycloakId(null);
        member.setStatus(MemberStatus.NO_ACCESS);
        member.setAccountCreatedByHopps(false);
        return true;
    }
}
