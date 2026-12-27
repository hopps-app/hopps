package app.hopps.chatbot.hoppler.faq.domain;

import app.hopps.chatbot.hoppler.knowledge.FaqEntry;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** A FAQ entry as stored. The chat reads it as a {@link FaqEntry}. */
@Entity
@Table(name = "faq_entry")
public class StoredFaq {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Id
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Topic topic;

    @Column(nullable = false)
    private String question;

    /** JSON array of strings. Kept as text so the column does not depend on the REST object mapper. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String variants = "[]";

    /** JSON array of channel names, empty for all channels. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String channels = "[]";

    @Column(name = "answer_de", nullable = false)
    private String answerDe;

    @Column(name = "answer_en")
    private String answerEn;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private String updatedBy;

    protected StoredFaq() {
    }

    public StoredFaq(FaqEntry entry, Instant now, String by) {
        this.id = entry.id();
        this.createdAt = now;
        apply(entry, now, by);
    }

    /** Takes over the content of the entry. */
    public void apply(FaqEntry entry, Instant now, String by) {
        this.topic = entry.topic();
        this.question = entry.question();
        this.variants = write(entry.variants());
        this.channels = write(entry.channels().stream().map(ConversationChannel::name).sorted().toList());
        this.answerDe = entry.answer().get("de");
        this.answerEn = entry.answerIn("en").orElse(null);
        this.updatedAt = now;
        this.updatedBy = by;
    }

    public void setActive(boolean active, Instant now, String by) {
        this.active = active;
        this.updatedAt = now;
        this.updatedBy = by;
    }

    public FaqEntry toEntry() {
        Map<String, String> answer = new HashMap<>();
        answer.put("de", answerDe);
        if (answerEn != null && !answerEn.isBlank()) {
            answer.put("en", answerEn);
        }
        Set<ConversationChannel> channelSet = read(channels).stream()
                .map(ConversationChannel::valueOf)
                .collect(Collectors.toSet());
        return new FaqEntry(id, topic, question, read(variants), answer, channelSet);
    }

    private static String write(List<String> values) {
        try {
            return JSON.writeValueAsString(values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A list cannot be written as JSON", e);
        }
    }

    private static List<String> read(String json) {
        try {
            return JSON.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A stored list is not valid JSON: " + json, e);
        }
    }

    public String getId() {
        return id;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
