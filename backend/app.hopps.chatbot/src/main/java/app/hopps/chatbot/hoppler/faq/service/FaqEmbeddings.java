package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.shared.embedding.EmbeddingService;
import dev.langchain4j.data.embedding.Embedding;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Keeps the vector of every FAQ entry up to date. It is computed when an entry is saved and filled in for entries
 * without one: the imported start set, entries saved while the model was missing.
 */
@ApplicationScoped
public class FaqEmbeddings {

    private static final Logger LOG = Logger.getLogger(FaqEmbeddings.class);

    private final EmbeddingService embeddings;
    private final StoredFaqRepository entries;
    private final EntityManager em;

    public FaqEmbeddings(EmbeddingService embeddings, StoredFaqRepository entries, EntityManager em) {
        this.embeddings = embeddings;
        this.entries = entries;
        this.em = em;
    }

    /** The phrases of an entry in the order of their position: the question, then each variant. */
    static List<String> phrasesOf(FaqEntry entry) {
        return Stream.concat(Stream.of(entry.question()), entry.variants().stream()).toList();
    }

    /**
     * Writes a vector for every phrase of the entry, which must be saved already, in place of the old ones. A failure
     * is logged and leaves the entry without phrases, so saving an entry never depends on the model.
     */
    public void store(FaqEntry entry) {
        if (!embeddings.available()) {
            return;
        }
        try {
            List<String> phrases = phrasesOf(entry);
            List<Embedding> vectors = phrases.stream().map(embeddings::embed).toList();
            em.createNativeQuery("delete from faq_phrase where entry_id = :id")
                    .setParameter("id", entry.id())
                    .executeUpdate();
            for (int i = 0; i < phrases.size(); i++) {
                em.createNativeQuery("insert into faq_phrase (entry_id, position, text, embedding) "
                        + "values (:id, :position, :text, cast(:vector as vector))")
                        .setParameter("id", entry.id())
                        .setParameter("position", i)
                        .setParameter("text", phrases.get(i))
                        .setParameter("vector", literal(vectors.get(i).vector()))
                        .executeUpdate();
            }
        } catch (RuntimeException e) {
            LOG.warnf(e, "The vectors of FAQ entry %s could not be computed", entry.id());
        }
    }

    /** Fills in the vectors that are missing. @return how many were added */
    public int fillMissing() {
        if (!embeddings.available()) {
            return 0;
        }
        int added = 0;
        for (String id : missing()) {
            var stored = entries.findById(id);
            if (stored != null) {
                QuarkusTransaction.requiringNew().run(() -> store(stored.toEntry()));
                added++;
            }
        }
        return added;
    }

    @Scheduled(every = "30s", delayed = "5s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void fillMissingRegularly() {
        try {
            int added = fillMissing();
            if (added > 0) {
                LOG.infof("Vectors computed for %d FAQ entries", added);
            }
        } catch (RuntimeException e) {
            LOG.warn("The missing FAQ vectors could not be computed", e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> missing() {
        return QuarkusTransaction.requiringNew()
                .call(
                        () -> em.createNativeQuery("select id from faq_entry e where not exists "
                                + "(select 1 from faq_phrase p where p.entry_id = e.id) order by id")
                                .getResultList());
    }

    /** pgvector reads a vector as text: [0.1,0.2,...]. */
    static String literal(float[] vector) {
        var out = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(String.format(Locale.ROOT, "%.6f", vector[i]));
        }
        return out.append(']').toString();
    }
}
