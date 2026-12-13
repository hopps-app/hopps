package app.hopps.member.service;

import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.service.PersistMemberDelegate;
import app.hopps.shared.retention.RetentionConfig;
import app.hopps.shared.retention.RetentionResult;
import app.hopps.shared.retention.RetentionTask;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Deletes invitations into an organization that are pending ({@link MemberStatus#INVITED} or
 * {@link MemberStatus#INVITATION_FAILED}) for longer than {@link RetentionConfig#invitations()}, counted from when they
 * were sent, so the name and address of someone who never joined are not kept without end (storage limitation, Art. 5
 * Abs. 1 lit. e DSGVO). To try again, an admin invites the person again.
 * <p>
 * A person who had nothing else in hopps is deleted with the invitation, and so is the identity provider account hopps
 * created for them, if it was never used ({@link PersistMemberDelegate#removeExpiredInvitation}). Each invitation is
 * deleted in a transaction of its own; one whose account the identity provider could not delete stays and is tried
 * again in the next run.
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
    PersistMemberDelegate persistMemberDelegate;

    @Override
    public String name() {
        return "invitations";
    }

    @Override
    public Optional<RetentionResult> prune(Instant now) {
        return retentionConfig.invitations().map(period -> {
            Instant cutoff = now.minus(period);
            List<Object[]> expired = QuarkusTransaction.requiringNew().call(() -> sentBefore(cutoff));
            int deleted = 0;
            for (Object[] invitation : expired) {
                if (delete((Long) invitation[0], (Long) invitation[1], cutoff)) {
                    deleted++;
                }
            }
            return new RetentionResult(deleted, cutoff);
        });
    }

    /** Member and organization id of each pending invitation sent before the cutoff. */
    private List<Object[]> sentBefore(Instant cutoff) {
        return memberRepository.getEntityManager()
                .createQuery("select mo.member.id, mo.organization.id from MemberOrganization mo"
                        + " where mo.status in :pending and mo.invitedAt < :cutoff", Object[].class)
                .setParameter("pending", PENDING)
                .setParameter("cutoff", cutoff)
                .getResultList();
    }

    private boolean delete(Long memberId, Long organizationId, Instant cutoff) {
        try {
            boolean deleted = QuarkusTransaction.requiringNew()
                    .call(() -> persistMemberDelegate.removeExpiredInvitation(memberId, organizationId, cutoff));
            if (deleted) {
                LOG.info("Deleted the expired invitation of member {} into organization {}", memberId, organizationId);
            }
            return deleted;
        } catch (RuntimeException e) {
            LOG.warn("Could not delete the expired invitation of member {} into organization {}", memberId,
                    organizationId, e);
            return false;
        }
    }
}
