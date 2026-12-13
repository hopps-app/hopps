package app.hopps.verband.repository;

import app.hopps.member.domain.MemberStatus;
import app.hopps.verband.domain.Verband;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class VerbandRepository implements PanacheRepository<Verband> {

    /** Key of the transaction-scoped advisory lock taken by {@link #lockHierarchy()}; any constant unique to it. */
    private static final long HIERARCHY_LOCK_KEY = 0x7665726261L;

    /**
     * The associations above and including the given one, as far as they are not deleted: the chain stops at the first
     * deleted association, as nothing below a deleted association is reached through it. Empty if the given association
     * is deleted itself. {@code union} ends the recursion even if the data ever held a cycle.
     */
    private static final String CHAIN_UP = """
            with recursive chain(id, parent_id) as (
                select v.id, v.parent_id from verband v where v.id = :verbandId and v.deleted_at is null
              union
                select p.id, p.parent_id from verband p
                join chain c on p.id = c.parent_id
                where p.deleted_at is null
            )
            """;

    public Verband findBySlug(String slug) {
        return find("slug", slug).firstResult();
    }

    /** The association with the slug, unless it is deleted; null otherwise. */
    public Verband findActiveBySlug(String slug) {
        return find("slug = ?1 and deletedAt is null", slug).firstResult();
    }

    /**
     * Locks the association's row until the current transaction ends, so changes to who manages it happen one after the
     * other: two managers who remove each other at the same moment cannot both pass the "last manager" check.
     */
    public void lockForManagerChange(long verbandId) {
        find("id", verbandId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResult();
    }

    /**
     * Locks the associations' rows until the current transaction ends, in the order of their ids so that two
     * transactions never wait for each other. Changes to an association's category presets and the organizations taking
     * them over happen one after the other this way.
     * <p>
     * {@code for no key update}, the mode {@code PESSIMISTIC_WRITE} takes on PostgreSQL, too: these locks exclude each
     * other, but not the {@code for key share} that inserting a row referencing an association (an organization, a
     * preset) takes, so a transaction that has inserted such a row and waits for these locks cannot deadlock with one
     * that holds them.
     */
    public void lockAll(Collection<Long> verbandIds) {
        if (verbandIds.isEmpty()) {
            return;
        }
        getEntityManager()
                .createNativeQuery("select id from verband where id in (:ids) order by id for no key update")
                .setParameter("ids", verbandIds)
                .getResultList();
    }

    /**
     * The association and all associations below it, each with the one above it (null for the topmost). Deleted
     * associations and what is below them are left out, as {@link #chainUp} stops at them. {@code union} ends the
     * recursion even if the data ever held a cycle.
     */
    public Map<Long, Long> subtree(long verbandId) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = getEntityManager()
                .createNativeQuery("""
                        with recursive below(id, parent_id) as (
                            select v.id, v.parent_id from verband v where v.id = :verbandId and v.deleted_at is null
                          union
                            select child.id, child.parent_id from verband child
                            join below b on child.parent_id = b.id
                            where child.deleted_at is null
                        )
                        select id, parent_id from below
                        """)
                .setParameter("verbandId", verbandId)
                .getResultList();
        Map<Long, Long> parents = new HashMap<>();
        for (Object[] row : rows) {
            parents.put(((Number) row[0]).longValue(), row[1] == null ? null : ((Number) row[1]).longValue());
        }
        return parents;
    }

    /**
     * What the member reaches as an association manager.
     *
     * @param ids
     *            the associations they manage, directly or as a sub-association of one they manage
     * @param pending
     *            those of their own appointments that are not {@link MemberStatus#ACTIVE} yet
     * @param parents
     *            the association above each of {@code ids} that has one
     */
    public record Managed(Set<Long> ids, Set<Long> pending, Map<Long, Long> parents) {

        public static final Managed NONE = new Managed(Set.of(), Set.of(), Map.of());

        /**
         * Whether one of the pending appointments is for the association or one above it. Only managed associations are
         * walked: a pending appointment is always for one of them, and the chain of managed associations stops where
         * the database's does, at a deleted one.
         */
        public boolean pendingInChainOf(Long verbandId) {
            Set<Long> seen = new HashSet<>();
            for (Long id = verbandId; id != null && ids.contains(id) && seen.add(id); id = parents.get(id)) {
                if (pending.contains(id)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * The associations the member manages, directly or as a sub-association of one they manage, which of their own
     * appointments are still pending, and the association above each. Deleted associations count for nothing, and
     * nothing below them is reached through them. {@code union} (rather than {@code union all}) ends the recursion even
     * if the data ever held a cycle: the recursive part only ever adds rows that are not pending.
     */
    public Managed managed(long memberId) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = getEntityManager()
                .createNativeQuery("""
                        with recursive managed(id, parent_id, pending) as (
                            select v.id, v.parent_id, vm.status <> :active from verband v
                            join verband_manager vm on vm.verband_id = v.id
                            where vm.member_id = :memberId and v.deleted_at is null
                          union
                            select child.id, child.parent_id, false from verband child
                            join managed parent on child.parent_id = parent.id
                            where child.deleted_at is null
                        )
                        select id, parent_id, pending from managed
                        """)
                .setParameter("memberId", memberId)
                .setParameter("active", MemberStatus.ACTIVE.name())
                .getResultList();
        Set<Long> ids = new HashSet<>();
        Set<Long> pending = new HashSet<>();
        Map<Long, Long> parents = new HashMap<>();
        for (Object[] row : rows) {
            long id = ((Number) row[0]).longValue();
            ids.add(id);
            if (row[1] != null) {
                parents.put(id, ((Number) row[1]).longValue());
            }
            if (Boolean.TRUE.equals(row[2])) {
                pending.add(id);
            }
        }
        return new Managed(Set.copyOf(ids), Set.copyOf(pending), Map.copyOf(parents));
    }

    /**
     * The ids of the associations the member manages, directly or as a sub-association of one they manage.
     *
     * @see #managed(long)
     */
    public Set<Long> managedVerbandIds(long memberId) {
        return managed(memberId).ids();
    }

    /**
     * The ids of the association and those above it, up to the first deleted one (see {@link #CHAIN_UP}).
     */
    public Set<Long> chainUp(long verbandId) {
        @SuppressWarnings("unchecked")
        List<Number> ids = getEntityManager()
                .createNativeQuery(CHAIN_UP + "select id from chain")
                .setParameter("verbandId", verbandId)
                .getResultList();
        return ids.stream().map(Number::longValue).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Turns the member's pending appointments for the association and those above it {@link MemberStatus#ACTIVE}: they
     * have started to work through them. A no-op for appointments that are active already.
     *
     * @return how many appointments changed
     */
    public int markAppointmentsActive(long memberId, long verbandId) {
        return getEntityManager()
                .createNativeQuery(CHAIN_UP + """
                        update verband_manager set status = :active
                        where member_id = :memberId and status <> :active and verband_id in (select id from chain)
                        """)
                .setParameter("verbandId", verbandId)
                .setParameter("memberId", memberId)
                .setParameter("active", MemberStatus.ACTIVE.name())
                .executeUpdate();
    }

    /**
     * How many appointments give somebody other than the given person access to the association: those for it and for
     * the associations above it (up to the first deleted one). An appointment of the same person above still counts, as
     * they keep managing the association through it.
     */
    public long countManagersExcept(long verbandId, long memberId) {
        return ((Number) getEntityManager()
                .createNativeQuery(CHAIN_UP + """
                        select count(*) from verband_manager vm
                        where vm.verband_id in (select id from chain)
                          and not (vm.verband_id = :verbandId and vm.member_id = :memberId)
                        """)
                .setParameter("verbandId", verbandId)
                .setParameter("memberId", memberId)
                .getSingleResult()).longValue();
    }

    /**
     * Makes changes to the tree of associations (moving one below another) happen one after the other until the current
     * transaction ends, so two moves at the same moment cannot each pass the cycle check and together put two
     * associations below each other. Creating an association needs no lock, as nothing can be below a new one.
     */
    public void lockHierarchy() {
        getEntityManager().createNativeQuery("select count(pg_advisory_xact_lock(:key))")
                .setParameter("key", HIERARCHY_LOCK_KEY)
                .getSingleResult();
    }

    /**
     * The shared side of {@link #lockHierarchy()}, until the current transaction ends: whoever relies on the
     * associations above one staying where they are while it works with them (category presets, organizations joining
     * or leaving) takes it before reading them, so no move happens in between. Shared holders do not wait for each
     * other.
     */
    public void lockHierarchyShared() {
        getEntityManager().createNativeQuery("select count(pg_advisory_xact_lock_shared(:key))")
                .setParameter("key", HIERARCHY_LOCK_KEY)
                .getSingleResult();
    }

    /**
     * Whether {@code descendantId} is {@code verbandId} itself or one of the associations below it, at any depth and
     * deleted or not: moving {@code verbandId} below such an association would close a cycle. Walks up from
     * {@code descendantId}; {@code union} ends the walk even if the data ever held a cycle.
     */
    public boolean isSelfOrBelow(long descendantId, long verbandId) {
        return ((Number) getEntityManager()
                .createNativeQuery("""
                        with recursive up(id, parent_id) as (
                            select v.id, v.parent_id from verband v where v.id = :descendantId
                          union
                            select p.id, p.parent_id from verband p join up u on p.id = u.parent_id
                        )
                        select count(*) from up where id = :verbandId
                        """)
                .setParameter("descendantId", descendantId)
                .setParameter("verbandId", verbandId)
                .getSingleResult()).longValue() > 0;
    }

    /** The association the organization belongs to, as stored; null if none, or if there is no such organization. */
    public Long verbandIdOfOrganization(long organizationId) {
        @SuppressWarnings("unchecked")
        List<Number> ids = getEntityManager()
                .createNativeQuery("select verband_id from organization where id = :id")
                .setParameter("id", organizationId)
                .getResultList();
        // A list, as the one row holds null for an organization without an association.
        return ids.isEmpty() || ids.get(0) == null ? null : ids.get(0).longValue();
    }

    /** Whether the member has a membership in the organization, as stored; an expired invitation is none. */
    public boolean isMember(long memberId, long organizationId) {
        return getEntityManager()
                .createQuery("select count(mo) from MemberOrganization mo"
                        + " where mo.member.id = :memberId and mo.organization.id = :organizationId"
                        + " and mo.status <> :expired", Long.class)
                .setParameter("memberId", memberId)
                .setParameter("organizationId", organizationId)
                .setParameter("expired", MemberStatus.EXPIRED)
                .getSingleResult() > 0;
    }

    /**
     * The association through which the member reaches the organization's association: the nearest one in the chain
     * from it upwards (up to the first deleted one) that the member manages themselves; null if there is none.
     */
    public Long nearestManagedInChain(long verbandId, long memberId) {
        @SuppressWarnings("unchecked")
        List<Number> ids = getEntityManager()
                .createNativeQuery("""
                        with recursive chain(id, parent_id, depth) as (
                            select v.id, v.parent_id, 0 from verband v where v.id = :verbandId and v.deleted_at is null
                          union
                            select p.id, p.parent_id, c.depth + 1 from verband p
                            join chain c on p.id = c.parent_id
                            where p.deleted_at is null and c.depth < 64
                        )
                        select c.id from chain c
                        join verband_manager vm on vm.verband_id = c.id and vm.member_id = :memberId
                        order by c.depth
                        limit 1
                        """)
                .setParameter("verbandId", verbandId)
                .setParameter("memberId", memberId)
                .getResultList();
        return ids.isEmpty() ? null : ids.get(0).longValue();
    }
}
