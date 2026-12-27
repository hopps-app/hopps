package app.hopps.chatbot.hoppler.faq.repository;

import app.hopps.chatbot.hoppler.faq.domain.StoredFaq;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Set;

@ApplicationScoped
public class StoredFaqRepository implements PanacheRepositoryBase<StoredFaq, String> {

    public List<StoredFaq> listActive() {
        return list("active = true order by id");
    }

    /** All ids, withdrawn ones included: a withdrawn entry must not come back with the next import. */
    public Set<String> allIds() {
        return Set.copyOf(getEntityManager().createQuery("select f.id from StoredFaq f", String.class).getResultList());
    }

    /** Changes whenever an entry is added or changed, for the instances to notice each other's edits. */
    public String version() {
        Object[] row = getEntityManager()
                .createQuery("select count(f), max(f.updatedAt) from StoredFaq f", Object[].class)
                .getSingleResult();
        return row[0] + "@" + row[1];
    }
}
