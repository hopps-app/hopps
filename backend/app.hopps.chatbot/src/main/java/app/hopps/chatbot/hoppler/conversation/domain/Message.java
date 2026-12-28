package app.hopps.chatbot.hoppler.conversation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One message of a conversation: the question of the person or the answer of Hoppler. */
@Entity
@Table(name = "chat_message")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MessageRole role;

    @Column(nullable = false)
    private String content;

    /** Only on answers. */
    @Enumerated(EnumType.STRING)
    private AnswerKind kind;

    @Column(name = "faq_id")
    private String faqId;

    /** Only on an unknown answer: its row in the question log, to mark it when the question is forwarded. */
    @Column(name = "question_log_id")
    private Long questionLogId;

    /** Articles the answer was based on, comma separated; only on explanations. */
    @Column(name = "article_ids")
    private String articleIds;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Message() {
    }

    public static Message question(UUID conversationId, String text, Instant now) {
        Message message = new Message();
        message.conversationId = conversationId;
        message.role = MessageRole.USER;
        message.content = text;
        message.createdAt = now;
        return message;
    }

    public static Message answer(UUID conversationId, String text, AnswerKind kind, String faqId,
            List<String> articleIds, Integer inputTokens, Integer outputTokens, Instant now) {
        Message message = new Message();
        message.conversationId = conversationId;
        message.role = MessageRole.ASSISTANT;
        message.content = text;
        message.kind = kind;
        message.faqId = faqId;
        message.articleIds = articleIds.isEmpty() ? null : String.join(",", articleIds);
        message.inputTokens = inputTokens;
        message.outputTokens = outputTokens;
        message.createdAt = now;
        return message;
    }

    public void linkQuestionLog(Long questionLogId) {
        this.questionLogId = questionLogId;
    }

    public Long getQuestionLogId() {
        return questionLogId;
    }

    public Long getId() {
        return id;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public MessageRole getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public AnswerKind getKind() {
        return kind;
    }

    public String getFaqId() {
        return faqId;
    }

    public List<String> getArticleIds() {
        return articleIds == null || articleIds.isBlank() ? List.of() : List.of(articleIds.split(","));
    }

    public Integer getInputTokens() {
        return inputTokens;
    }

    public Integer getOutputTokens() {
        return outputTokens;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
