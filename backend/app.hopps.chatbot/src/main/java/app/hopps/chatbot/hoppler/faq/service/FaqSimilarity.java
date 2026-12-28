package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.embedding.EmbeddingService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;

import java.util.List;

/**
 * Finds the active FAQ entries that ask almost the same as a text (ADR 0008). The text is compared with every phrase of
 * every entry, by the cosine of their vectors, and an entry counts with its best phrase.
 */
@ApplicationScoped
public class FaqSimilarity {

    /** An entry that asks almost the same, with the phrase that came closest and its cosine (0 to 1). */
    public record Match(String id, Topic topic, String question, String phrase, double score) {
    }

    private final EmbeddingService embeddings;
    private final EntityManager em;
    private final HopplerConfig config;

    public FaqSimilarity(EmbeddingService embeddings, EntityManager em, HopplerConfig config) {
        this.embeddings = embeddings;
        this.em = em;
        this.config = config;
    }

    /**
     * @param text
     *            what the team typed
     * @param exceptId
     *            an entry to leave out, the one being edited; may be null
     *
     * @return the closest entries from the threshold up, best first; empty without the model or without text
     */
    @SuppressWarnings("unchecked")
    public List<Match> find(String text, String exceptId) {
        if (text == null || text.isBlank() || !embeddings.available()) {
            return List.of();
        }
        String vector = FaqEmbeddings.literal(embeddings.embed(text.strip()).vector());
        List<Object[]> rows = em.createNativeQuery("""
                select e.id, e.topic, e.question, best.text, best.score
                from (select entry_id, text, score
                      from (select entry_id, text, 1 - (embedding <=> cast(:vector as vector)) as score,
                                   row_number() over (partition by entry_id
                                                      order by embedding <=> cast(:vector as vector)) as rank
                            from faq_phrase) ranked
                      where rank = 1) best
                join faq_entry e on e.id = best.entry_id
                where e.active and best.score >= :threshold and (cast(:except as varchar) is null or e.id <> :except)
                order by best.score desc
                limit :max
                """)
                .setParameter("vector", vector)
                .setParameter("threshold", config.faq().similarityThreshold())
                .setParameter("except", exceptId)
                .setParameter("max", config.faq().similarMax())
                .getResultList();
        return rows.stream()
                .map(row -> new Match((String) row[0], Topic.valueOf((String) row[1]), (String) row[2],
                        (String) row[3], ((Number) row[4]).doubleValue()))
                .toList();
    }
}
