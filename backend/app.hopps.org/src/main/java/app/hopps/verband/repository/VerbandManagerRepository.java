package app.hopps.verband.repository;

import app.hopps.verband.domain.VerbandManager;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class VerbandManagerRepository implements PanacheRepository<VerbandManager> {

    /**
     * Whether the person manages any association, as stored. Such a person stays in hopps when their last membership
     * ends, as they still work through the association.
     */
    public boolean isManagerAnywhere(long memberId) {
        return count("member.id", memberId) > 0;
    }
}
