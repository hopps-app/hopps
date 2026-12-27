package app.hopps.chatbot.hoppler.faq.repository;

import app.hopps.chatbot.hoppler.faq.domain.FaqChange;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class FaqChangeRepository implements PanacheRepository<FaqChange> {

    /** The history of an entry, newest first. */
    public List<FaqChange> listByEntry(String entryId) {
        return list("entryId = ?1 order by changedAt desc, id desc", entryId);
    }
}
