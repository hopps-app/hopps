package app.hopps.chatbot.hoppler.question.domain;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * What was asked, as one neutral sentence with the topic and how it was answered. Has no link to a conversation or a
 * person: it is the anonymous statistic of what hopps does not explain well enough yet.
 */
@Entity
@Table(name = "question_log")
public class QuestionLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConversationChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Topic topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AnswerKind kind;

    @Column(name = "faq_id")
    private String faqId;

    @Column(nullable = false)
    private String summary;

    /** Set when the question was forwarded to the team as a report. */
    @Column(nullable = false)
    private boolean forwarded;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected QuestionLogEntry() {
    }

    public QuestionLogEntry(ConversationChannel channel, Topic topic, AnswerKind kind, String faqId, String summary,
            Instant now) {
        this.channel = channel;
        this.topic = topic;
        this.kind = kind;
        this.faqId = faqId;
        this.summary = summary;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public ConversationChannel getChannel() {
        return channel;
    }

    public Topic getTopic() {
        return topic;
    }

    public AnswerKind getKind() {
        return kind;
    }

    public String getFaqId() {
        return faqId;
    }

    public String getSummary() {
        return summary;
    }

    public void markForwarded() {
        this.forwarded = true;
    }

    public boolean isForwarded() {
        return forwarded;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
