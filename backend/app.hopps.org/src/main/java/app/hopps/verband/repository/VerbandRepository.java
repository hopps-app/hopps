package app.hopps.verband.repository;

import app.hopps.verband.domain.Verband;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class VerbandRepository implements PanacheRepository<Verband> {

    public Verband findBySlug(String slug) {
        return find("slug", slug).firstResult();
    }

    /**
     * The ids of the associations the member manages, directly or as a sub-association of one they manage. Deleted
     * associations count for nothing, and nothing below them is reached through them. {@code union} (rather than
     * {@code union all}) ends the recursion even if the data ever held a cycle.
     */
    public Set<Long> managedVerbandIds(long memberId) {
        @SuppressWarnings("unchecked")
        List<Number> ids = getEntityManager()
                .createNativeQuery("""
                        with recursive managed(id) as (
                            select v.id from verband v
                            join verband_manager vm on vm.verband_id = v.id
                            where vm.member_id = :memberId and v.deleted_at is null
                          union
                            select child.id from verband child
                            join managed parent on child.parent_id = parent.id
                            where child.deleted_at is null
                        )
                        select id from managed
                        """)
                .setParameter("memberId", memberId)
                .getResultList();
        return ids.stream().map(Number::longValue).collect(Collectors.toUnmodifiableSet());
    }
}
