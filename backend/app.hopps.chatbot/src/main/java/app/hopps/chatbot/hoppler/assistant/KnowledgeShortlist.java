package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.faq.service.FaqSimilarity;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeIndex;
import app.hopps.chatbot.hoppler.shared.config.HopplerConfig;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.embedding.EmbeddingService;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Picks the FAQ entries closest to a question by the cosine of their phrases, so the intent router reads a short list
 * instead of the whole FAQ (ADR 0008). The articles stay complete: the router needs them to explain when no entry fits.
 * Without the model, or when anything fails, the router gets the full lists as before.
 */
@ApplicationScoped
public class KnowledgeShortlist {

    private static final Logger LOG = Logger.getLogger(KnowledgeShortlist.class);

    private final EmbeddingService embeddings;
    private final FaqSimilarity similarity;
    private final KnowledgeCatalog catalog;
    private final HopplerConfig config;

    public KnowledgeShortlist(EmbeddingService embeddings, FaqSimilarity similarity, KnowledgeCatalog catalog,
            HopplerConfig config) {
        this.embeddings = embeddings;
        this.similarity = similarity;
        this.catalog = catalog;
        this.config = config;
    }

    /** The lists for the router with the configured number of FAQ entries. */
    public KnowledgeIndex index(ConversationChannel channel, String question) {
        return index(channel, question, config.router().faqCandidates());
    }

    public KnowledgeIndex index(ConversationChannel channel, String question, int faqCount) {
        KnowledgeIndex full = catalog.index(channel);
        if (question == null || question.isBlank() || !embeddings.available()) {
            return full;
        }
        List<FaqEntry> entries = catalog.current().faqFor(channel);
        if (entries.size() <= faqCount) {
            return full;
        }
        try {
            return KnowledgeIndex.of(catalog.current(), channel, closestFaq(entries, question, faqCount), null);
        } catch (RuntimeException e) {
            LOG.warnf(e, "The shortlist could not be made, the router reads the full lists");
            return full;
        }
    }

    /** The closest entries; entries without vectors cannot be ranked and are always listed. */
    private Set<String> closestFaq(List<FaqEntry> entries, String question, int count) {
        Map<String, Double> ranking = similarity.ranking(question);
        Set<String> ids = new HashSet<>();
        int ranked = 0;
        Set<String> offered = entries.stream().map(FaqEntry::id).collect(java.util.stream.Collectors.toSet());
        for (String id : ranking.keySet()) {
            if (offered.contains(id) && ranked < count) {
                ids.add(id);
                ranked++;
            }
        }
        offered.stream().filter(id -> !ranking.containsKey(id)).forEach(ids::add);
        return ids;
    }
}
