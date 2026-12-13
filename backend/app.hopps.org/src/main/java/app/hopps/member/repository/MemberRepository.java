package app.hopps.member.repository;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.organization.domain.Organization;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@ApplicationScoped
public class MemberRepository implements PanacheRepository<Member> {

    /** Answer (text/plain) for a member id in a request body that is unknown or of another organization. */
    public static final String MEMBER_NOT_FOUND = "Member not found";

    /**
     * Flips a member to {@link MemberStatus#ACTIVE}. Written as a bulk update rather than through the entity on
     * purpose: the member is typically resolved outside a transaction and therefore detached, and the update has to be
     * a no-op for members that already are active so it can be attempted on every request.
     *
     * @return whether this call changed the row
     */
    public boolean markActive(Long memberId) {
        return update("status = ?1 where id = ?2 and status <> ?1", MemberStatus.ACTIVE, memberId) > 0;
    }

    /**
     * Flips the member's membership in the given organization to {@link MemberStatus#ACTIVE}: they have started working
     * there. A bulk update for the same reasons as {@link #markActive(Long)}; a no-op for a membership that already is
     * active, for an expired invitation, and for one that does not exist.
     *
     * @return whether this call changed the row
     */
    public boolean markMembershipActive(Long memberId, Long organizationId) {
        return getEntityManager()
                .createQuery("update MemberOrganization mo set mo.status = :active"
                        + " where mo.member.id = :memberId and mo.organization.id = :organizationId"
                        + " and mo.status in :pending")
                .setParameter("active", MemberStatus.ACTIVE)
                .setParameter("pending", List.of(MemberStatus.INVITED, MemberStatus.INVITATION_FAILED))
                .setParameter("memberId", memberId)
                .setParameter("organizationId", organizationId)
                .executeUpdate() > 0;
    }

    /**
     * Loads a member named by an id in a request body (e.g. the responsible member of a bommel). Only members of the
     * given organization are found, so a foreign id never links (and later shows) someone of another organization.
     *
     * @param organization
     *            the organization of the request; null (no organization) finds nothing
     *
     * @throws BadRequestException
     *             (400, text/plain {@value #MEMBER_NOT_FOUND}) if there is no such member in the organization; the same
     *             answer for unknown and foreign ids, so it never tells whether a foreign id exists
     */
    public Member findInOrganization(long memberId, Organization organization) {
        Member member = organization == null ? null
                : find("select m from Member m join m.organizationMemberships mo"
                        + " where m.id = ?1 and mo.organization.id = ?2", memberId, organization.getId())
                                .firstResult();
        if (member == null) {
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST)
                    .entity(MEMBER_NOT_FOUND)
                    .type(MediaType.TEXT_PLAIN)
                    .build());
        }
        return member;
    }

    public Member findByEmail(String email) {
        return find("email", email).firstResult();
    }

    /**
     * Looks up a member by email regardless of capitalization, as identity providers treat addresses: an invitation to
     * {@code Kim@Example.test} is for the person stored as {@code kim@example.test}.
     */
    public Member findByEmailIgnoreCase(String email) {
        if (email == null) {
            return null;
        }
        return find("lower(email) = ?1", email.toLowerCase(Locale.ROOT)).firstResult();
    }

    /**
     * Looks up a member by their stable Keycloak user id (the JWT {@code sub} claim). This is the canonical way to
     * resolve the currently authenticated member, since the Keycloak id never changes.
     */
    public Member findByKeycloakId(String keycloakId) {
        if (keycloakId == null) {
            return null;
        }
        return find("keycloakId", keycloakId).firstResult();
    }

    /**
     * Throttled "last seen" stamp for the member with the given Keycloak id. Performs a single bulk UPDATE that only
     * writes when the member's {@code lastSeenAt} is null or older than {@code staleBefore}, so a burst of requests
     * results in at most one write per throttle window. No-op when {@code keycloakId} is null.
     *
     * @return the number of rows updated (0 when throttled or the member is unknown)
     */
    @Transactional
    public int touchLastSeen(String keycloakId, Instant now, Instant staleBefore) {
        if (keycloakId == null) {
            return 0;
        }
        return update("lastSeenAt = ?1 where keycloakId = ?2 and (lastSeenAt is null or lastSeenAt < ?3)",
                now, keycloakId, staleBefore);
    }
}
