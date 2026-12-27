package app.hopps.verband.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.organization.domain.Organization;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.repository.VerbandRepository;
import app.hopps.verband.repository.VerbandRepository.Managed;
import io.quarkus.arc.Arc;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * Decides what a person reaches as an association manager: every association they manage, every association below
 * those, and every organization that belongs to one of them. Deleted associations count for nothing, and nothing below
 * them is reached through them.
 * <p>
 * Within an HTTP request the answer is asked for once per person and kept for the rest of the request
 * ({@link VerbandAccessMemo}); outside a request (jobs, tests calling services) every call asks the database.
 */
@ApplicationScoped
public class VerbandAccess {

    private static final Logger LOG = LoggerFactory.getLogger(VerbandAccess.class);

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandAccessMemo memo;

    @Inject
    TenancyService tenancyService;

    /**
     * The ids of the associations the member manages, including all sub-associations below them; empty for a member not
     * stored yet.
     */
    public Set<Long> managedVerbandIds(Member member) {
        return managed(member).ids();
    }

    /**
     * Whether the member manages the association the organization belongs to, or one above it. Asks the database only
     * for an organization that belongs to an association.
     */
    public boolean managesOrganization(Member member, Organization organization) {
        if (organization == null || organization.getVerband() == null) {
            return false;
        }
        // Reading the id leaves the lazy association uninitialized, also on a detached organization.
        return managedVerbandIds(member).contains(organization.getVerband().getId());
    }

    /** Whether the member manages the association, or one above it. */
    public boolean managesVerband(Member member, Verband verband) {
        return verband != null && managedVerbandIds(member).contains(verband.getId());
    }

    /**
     * Marks the member's pending appointments for the association and those above it as {@link MemberStatus#ACTIVE}: an
     * appointment counts as taken up once the person works through it, in the association itself or in an organization
     * below it. Like the activity of a membership: nothing to do in the common case (decided on what is known about the
     * member in this request already), its own transaction, and failures are logged, not thrown.
     *
     * @param member
     *            the member behind the request
     * @param verbandId
     *            the association the request works in, or the one of the organization it works in
     */
    public void recordActivity(Member member, Long verbandId) {
        if (member == null || member.id == null || verbandId == null) {
            return;
        }
        Managed managed = managed(member);
        if (managed.pending().isEmpty() || !managed.pendingInChainOf(verbandId)) {
            return;
        }
        try {
            int changed = QuarkusTransaction.requiringNew()
                    .call(() -> verbandRepository.markAppointmentsActive(member.id, verbandId));
            if (changed > 0) {
                LOG.info("Member {} works through association {}, {} appointment(s) now {}", member.id, verbandId,
                        changed, MemberStatus.ACTIVE);
            }
            forget(member);
        } catch (RuntimeException e) {
            LOG.warn("Could not mark the appointments of member {} as active", member.id, e);
        }
    }

    /**
     * The association through which the member acts in the organization, for the audit trail: if they are no member of
     * it but reach it as a manager, the nearest association from the organization's upwards that they manage
     * themselves; null if they are a member there, or reach it otherwise not at all.
     *
     * @param organizationId
     *            the organization acted in, or null for none
     */
    public Long actingVerbandId(Member member, Long organizationId) {
        if (member == null || member.id == null || organizationId == null || managed(member).ids().isEmpty()) {
            return null;
        }
        Long verbandId = verbandRepository.verbandIdOfOrganization(organizationId);
        if (verbandId == null || !managed(member).ids().contains(verbandId)
                || verbandRepository.isMember(member.id, organizationId)) {
            return null;
        }
        return verbandRepository.nearestManagedInChain(verbandId, member.id);
    }

    /** Forgets what is known about the member in this request, after a change to what they manage. */
    public void forget(Member member) {
        if (member != null && member.id != null && requestActive()) {
            memo.forget(member.id);
        }
    }

    /** Forgets what is known about anyone in this request, after a change that may affect several people. */
    public void forgetAll() {
        if (requestActive()) {
            memo.clear();
        }
    }

    private Managed managed(Member member) {
        // A single-tenant installation has one organization and no associations.
        if (member == null || member.id == null || tenancyService.isSingle()) {
            return Managed.NONE;
        }
        if (!requestActive()) {
            return verbandRepository.managed(member.id);
        }
        Managed known = memo.get(member.id);
        if (known == null) {
            known = verbandRepository.managed(member.id);
            memo.put(member.id, known);
        }
        return known;
    }

    private static boolean requestActive() {
        return Arc.container().requestContext().isActive();
    }
}
