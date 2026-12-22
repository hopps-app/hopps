package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.knowledge.Article;
import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Collects the material for an explanation: the articles the router picked, the articles of the previous answer so a
 * follow-up keeps its context, and the FAQ of the topic. When no article is known at all, the articles of the routed
 * topic are loaded, or every article when the topic has none. {@code hoppler_router_fallback_total} counts these cases
 * with the label {@code scope} ({@code topic} or {@code all}).
 */
@ApplicationScoped
public class ContextAssembler {

    static final int MAX_ARTICLES = 5;
    static final String GERMAN = "de";

    private final KnowledgeCatalog catalog;
    private final MeterRegistry registry;

    @Inject
    public ContextAssembler(KnowledgeCatalog catalog, MeterRegistry registry) {
        this.catalog = catalog;
        this.registry = registry;
    }

    /**
     * @param previousArticleIds
     *            the articles of the previous assistant message, empty for the first one
     * @param lang
     *            language of the person; FAQ answers fall back to German
     */
    public AssistantContext assemble(ConversationChannel channel, Route route, List<String> previousArticleIds,
            String lang) {
        Map<String, Article> articles = new LinkedHashMap<>();
        addKnown(articles, route.articleIds(), channel);
        addKnown(articles, previousArticleIds, channel);

        boolean fallback = articles.isEmpty();
        if (fallback) {
            List<Article> offered = catalog.articlesFor(channel);
            List<Article> ofTopic = offered.stream()
                    .filter(article -> article.topic() == route.topic())
                    .toList();
            boolean topicScope = !ofTopic.isEmpty() && route.topic() != Topic.OTHER;
            (topicScope ? ofTopic : offered).forEach(article -> articles.put(article.id(), article));
            countFallback(topicScope ? "topic" : "all");
        }

        List<FaqEntry> faq = new ArrayList<>();
        catalog.faq(route.faqId(), channel).ifPresent(faq::add);
        catalog.faqOfTopic(route.topic(), channel).stream().filter(entry -> !faq.contains(entry)).forEach(faq::add);

        return new AssistantContext(material(articles.values(), faq, lang), List.copyOf(articles.keySet()), fallback);
    }

    private void countFallback(String scope) {
        registry.counter("hoppler_router_fallback_total", "scope", scope).increment();
    }

    private void addKnown(Map<String, Article> target, List<String> ids, ConversationChannel channel) {
        for (String id : ids) {
            if (target.size() == MAX_ARTICLES) {
                return;
            }
            catalog.article(id, channel).ifPresent(article -> target.putIfAbsent(article.id(), article));
        }
    }

    private static String material(Iterable<Article> articles, List<FaqEntry> faq, String lang) {
        StringBuilder text = new StringBuilder();
        for (Article article : articles) {
            text.append("## Artikel: ").append(article.title()).append("\n").append(article.body()).append("\n\n");
        }
        for (FaqEntry entry : faq) {
            String answer = entry.answerIn(lang).or(() -> entry.answerIn(GERMAN)).orElse("");
            text.append("## FAQ: ").append(entry.question()).append("\n").append(answer).append("\n\n");
        }
        return text.toString().stripTrailing();
    }
}
