package app.hopps.verband.repository;

import app.hopps.verband.domain.VerbandCategoryGroup;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class VerbandCategoryGroupRepository implements PanacheRepository<VerbandCategoryGroup> {

    /** The presets of the given associations, oldest first, with their association. */
    public List<VerbandCategoryGroup> listOf(Collection<Long> verbandIds) {
        if (verbandIds.isEmpty()) {
            return List.of();
        }
        return find("select g from VerbandCategoryGroup g join fetch g.verband where g.verband.id in ?1 order by g.id",
                verbandIds).list();
    }

    /** The preset with the given source key, if any. */
    public Optional<VerbandCategoryGroup> findBySourceKey(String sourceKey) {
        return find("sourceKey", sourceKey).firstResultOptional();
    }
}
