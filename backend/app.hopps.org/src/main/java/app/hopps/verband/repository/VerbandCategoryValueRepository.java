package app.hopps.verband.repository;

import app.hopps.verband.domain.VerbandCategoryValue;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class VerbandCategoryValueRepository implements PanacheRepository<VerbandCategoryValue> {

    /** Every value of the preset, withdrawn ones included, in tree order of their sort index. */
    public List<VerbandCategoryValue> listOf(long groupId) {
        return find("select v from VerbandCategoryValue v left join fetch v.parent where v.group.id = ?1"
                + " order by v.sortIndex, v.id", groupId).list();
    }

    /** The highest sort index in the preset, or -1 for none. */
    public int maxSortIndex(long groupId) {
        Integer max = getEntityManager()
                .createQuery("select max(v.sortIndex) from VerbandCategoryValue v where v.group.id = :groupId",
                        Integer.class)
                .setParameter("groupId", groupId)
                .getSingleResult();
        return max == null ? -1 : max;
    }
}
