package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeIndex;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Asks the {@link IntentRouter} how to answer a question. RegioAI does not enforce a response format, so the answer is
 * validated here; one invalid answer is retried once, then the route falls back to a full explanation.
 */
@ApplicationScoped
public class RoutingService {

    private static final Logger LOG = Logger.getLogger(RoutingService.class);
    private static final int ATTEMPTS = 2;

    private final IntentRouter router;
    private final KnowledgeCatalog catalog;
    private final RouteParser parser;

    @Inject
    public RoutingService(IntentRouter router, KnowledgeCatalog catalog, ObjectMapper mapper) {
        this.router = router;
        this.catalog = catalog;
        this.parser = new RouteParser(catalog, mapper);
    }

    /**
     * @param explain
     *            the person asked for a longer explanation of a FAQ answer, so the stored answer is not sent again
     * @param recentMessages
     *            the last messages of the conversation, already formatted as text
     */
    public Route route(ConversationChannel channel, MessageMode mode, boolean explain, String question,
            String recentMessages) {
        KnowledgeIndex index = catalog.index(channel);
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            String raw = router.route(question, recentMessages, explain, index.faq(), index.articles());
            var route = parser.parse(raw, channel, mode == MessageMode.ASK && !explain);
            if (route.isPresent()) {
                return route.get();
            }
            LOG.warnf("Router answer %d of %d is not usable", attempt, ATTEMPTS);
        }
        return Route.fallback();
    }
}
