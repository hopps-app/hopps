package app.hopps.chatbot.hoppler.faq.service;

import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.embedding.EmbeddingService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
     * Every active entry with the cosine of its best phrase, closest first. Entries without vectors are missing.
     *
     * @return entry id to score; empty without the model or without text
     */
    @SuppressWarnings("unchecked")
    public Map<String, Double> ranking(String text) {
        if (text == null || text.isBlank() || !embeddings.available()) {
            return Map.of();
        }
        String vector = FaqEmbeddings.literal(embeddings.embed(text.strip()).vector());
        List<Object[]> rows = em.createNativeQuery("""
                select e.id, max(1 - (p.embedding <=> cast(:vector as vector))) as score
                from faq_phrase p join faq_entry e on e.id = p.entry_id
                where e.active
                group by e.id
                order by score desc
                """).setParameter("vector", vector).getResultList();
        Map<String, Double> ranking = new LinkedHashMap<>();
        rows.forEach(row -> ranking.put((String) row[0], ((Number) row[1]).doubleValue()));
        return ranking;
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
