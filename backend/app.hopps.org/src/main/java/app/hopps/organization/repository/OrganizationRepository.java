package app.hopps.organization.repository;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Organization;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@ApplicationScoped
public class OrganizationRepository implements PanacheRepository<Organization> {

    public Organization findBySlug(String slug) {
        return find("slug", slug).firstResult();
    }

    /**
     * Locks the organization's row until the current transaction ends, so changes to who owns it happen one after the
     * other. Without it, two owners could demote or remove each other at the same moment, each seeing the other as the
     * remaining owner. Needs an open transaction.
     */
    public void lockForOwnerChange(Organization organization) {
        find("id", organization.getId()).withLock(LockModeType.PESSIMISTIC_WRITE).firstResult();
    }

    /**
     * How many owners the organization has besides the given member, as stored: committed changes of other transactions
     * count, the current one's not yet flushed ones do not. An expired invitation is no owner. Call it after
     * {@link #lockForOwnerChange}.
     */
    public long countOwnersExcept(Organization organization, Member member) {
        return MemberOrganization.count("organization.id = ?1 and role = ?2 and member.id <> ?3 and status <> ?4",
                organization.getId(), Role.OWNER, member.id, MemberStatus.EXPIRED);
    }

    /**
     * Whether the organization belongs to an association, as stored. Call it after {@link #lockForOwnerChange}, so it
     * stays that way until the current transaction ends.
     */
    public boolean belongsToVerband(Organization organization) {
        return count("id = ?1 and verband is not null", organization.getId()) > 0;
    }

    /**
     * The member's role in the organization as stored, read from the database even if the member and their memberships
     * are already loaded, so a role changed by another transaction in the meantime counts. Call it after
     * {@link #lockForOwnerChange}, so it stays that way until the current transaction ends.
     */
    public Optional<Role> storedRoleOf(Organization organization, Member member) {
        return getEntityManager()
                .createQuery("select mo.role from MemberOrganization mo"
                        + " where mo.organization.id = :organizationId and mo.member.id = :memberId", Role.class)
                .setParameter("organizationId", organization.getId())
                .setParameter("memberId", member.id)
                .setMaxResults(1)
                .getResultList()
                .stream()
                .findFirst();
    }
}
