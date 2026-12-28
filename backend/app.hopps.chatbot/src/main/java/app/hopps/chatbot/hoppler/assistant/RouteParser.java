package app.hopps.chatbot.hoppler.assistant;

import app.hopps.chatbot.hoppler.knowledge.KnowledgeCatalog;
import app.hopps.chatbot.hoppler.knowledge.KnowledgeIndex;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Turns the router's text into a {@link Route} and checks it against the knowledge: unknown FAQ labels and article ids
 * are dropped, so the model can never make the backend send something that does not exist.
 */
final class RouteParser {

    static final int MAX_ARTICLES = 3;
    static final int MAX_SUMMARY_CHARS = 200;

    private final KnowledgeCatalog catalog;
    private final ObjectMapper mapper;

    RouteParser(KnowledgeCatalog catalog, ObjectMapper mapper) {
        this.catalog = catalog;
        this.mapper = mapper;
    }

    /** Empty when the text holds no JSON object or no valid {@code kind}. */
    Optional<Route> parse(String raw, ConversationChannel channel, boolean faqAllowed, KnowledgeIndex index) {
        JsonNode json = readObject(raw);
        if (json == null) {
            return Optional.empty();
        }
        Route.Kind kind = kind(json.path("kind").asText(""));
        if (kind == null) {
            return Optional.empty();
        }

        // The router names an entry by its label in the list, FAQ07, not by its id
        String faqId = index.faqIdOf(text(json, "faqId")).orElse(null);
        if (kind == Route.Kind.FAQ && (!faqAllowed || faqId == null || catalog.faq(faqId, channel).isEmpty())) {
            kind = Route.Kind.EXPLAIN;
        }
        return Optional
                .of(new Route(kind, kind == Route.Kind.FAQ ? faqId : null, articleIds(json.path("articleIds"), channel),
                        topic(text(json, "topic")), summary(text(json, "summary"))));
    }

    private JsonNode readObject(String raw) {
        if (raw == null) {
            return null;
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            JsonNode node = mapper.readTree(raw.substring(start, end + 1));
            return node.isObject() ? node : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Route.Kind kind(String value) {
        try {
            return Route.Kind.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String text(JsonNode json, String field) {
        JsonNode node = json.path(field);
        return node.isTextual() && !node.asText().isBlank() ? node.asText().trim() : null;
    }

    private List<String> articleIds(JsonNode node, ConversationChannel channel) {
        List<String> ids = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                String id = item.isTextual() ? item.asText().trim() : null;
                if (id != null && !ids.contains(id) && catalog.article(id, channel).isPresent()) {
                    ids.add(id);
                }
            }
        }
        return ids.size() > MAX_ARTICLES ? List.copyOf(ids.subList(0, MAX_ARTICLES)) : List.copyOf(ids);
    }

    private static Topic topic(String value) {
        if (value == null) {
            return Topic.OTHER;
        }
        try {
            return Topic.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Topic.OTHER;
        }
    }

    private static String summary(String value) {
        if (value == null) {
            return "";
        }
        return value.length() > MAX_SUMMARY_CHARS ? value.substring(0, MAX_SUMMARY_CHARS) : value;
    }
}
