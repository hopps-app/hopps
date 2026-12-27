package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Asks the {@link ReportWriter} for a draft and checks the answer. One unusable answer is retried once, then the draft
 * fails with a {@link ReportDraftException}.
 */
@ApplicationScoped
public class ReportDrafter {

    private static final Logger LOG = Logger.getLogger(ReportDrafter.class);
    private static final int ATTEMPTS = 2;
    static final int TITLE_MAX = 140;
    static final int DESCRIPTION_MAX = 5000;
    private static final String TOPICS = Arrays.stream(Topic.values())
            .map(Enum::name)
            .collect(Collectors.joining(", "));

    private final ReportWriter writer;
    private final ObjectMapper mapper;

    public ReportDrafter(ReportWriter writer, ObjectMapper mapper) {
        this.writer = writer;
        this.mapper = mapper;
    }

    public ReportContent write(ReportType type, String instructions, String transcript, String lang) {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            String raw = writer.write(transcript, type.name(), instructions, lang, TOPICS);
            ReportContent content = parse(type, raw);
            if (content != null) {
                return content;
            }
            LOG.warnf("Report draft %d of %d is not usable", attempt, ATTEMPTS);
        }
        throw new ReportDraftException("No usable draft for a " + type);
    }

    /** {@code null} when the text holds no JSON object, no title or no description; an unknown topic becomes OTHER. */
    ReportContent parse(ReportType type, String raw) {
        JsonNode json = readObject(raw);
        if (json == null) {
            return null;
        }
        String title = text(json, "title");
        String description = text(json, "description");
        if (title.isBlank() || description.isBlank()) {
            return null;
        }
        return new ReportContent(type, topic(text(json, "topic")), cut(title, TITLE_MAX),
                cut(description, DESCRIPTION_MAX));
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

    private static String text(JsonNode json, String field) {
        JsonNode node = json.path(field);
        return node.isTextual() ? node.asText().strip() : "";
    }

    private static Topic topic(String value) {
        return Arrays.stream(Topic.values())
                .filter(t -> t.name().equalsIgnoreCase(value))
                .findFirst()
                .orElse(Topic.OTHER);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max).stripTrailing();
    }
}
