package app.hopps.chatbot.hoppler.forward.domain;

import app.hopps.chatbot.hoppler.shared.domain.Topic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;

/**
 * A report the person confirmed and sent to the team: a bug, a feature request, a complaint or a forwarded question.
 * The team keeps or deletes it in the admin app.
 */
@Entity
@Table(name = "forwarded_question")
public class ForwardedQuestion {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Topic topic;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportSource source;

    @Column(name = "reporter_name")
    private String reporterName;

    @Column(name = "reporter_org_name")
    private String reporterOrgName;

    @Column(name = "reporter_org_id")
    private Long reporterOrgId;

    @Column(name = "reporter_email")
    private String reporterEmail;

    @Column(name = "user_sub")
    private String userSub;

    /** Empty after the transcript was deleted by the retention job. */
    @Column(name = "conversation_id")
    private UUID conversationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "done_at")
    private Instant doneAt;

    /** The answer of the team to a question that is not in the FAQ, only for this question. */
    @Column(name = "answer_text", columnDefinition = "text")
    private String answerText;

    /** The FAQ entry that answers the question. */
    @Column(name = "faq_entry_id")
    private String faqEntryId;

    @Column(name = "answered_by")
    private String answeredBy;

    @Column(name = "answered_at")
    private Instant answeredAt;

    protected ForwardedQuestion() {
    }

    public ForwardedQuestion(Topic topic, String title, String description, ReportSource source,
            Instant now) {
        this.id = UUID.randomUUID();
        this.topic = topic;
        this.title = title;
        this.description = description;
        this.source = source;
        this.status = QuestionStatus.NEW;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Who sent it. Any value may be {@code null}: on the website the contact is optional. */
    public void setReporter(String name, String email, String orgName, Long orgId, String userSub) {
        this.reporterName = name;
        this.reporterEmail = email;
        this.reporterOrgName = orgName;
        this.reporterOrgId = orgId;
        this.userSub = userSub;
    }

    public void setConversationId(UUID conversationId) {
        this.conversationId = conversationId;
    }

    /** Moves the report to {@code to}; {@code doneAt} is set while it is done and cleared when it is reopened. */
    public void changeStatus(QuestionStatus to, Instant now) {
        this.status = to;
        this.updatedAt = now;
        this.doneAt = to == QuestionStatus.DONE ? now : null;
    }

    /** Answers the question by a FAQ entry or by a text; exactly one of them is given. The report is done. */
    public void answer(String faqEntryId, String text, String by, Instant now) {
        this.faqEntryId = faqEntryId;
        this.answerText = text;
        this.answeredBy = by;
        this.answeredAt = now;
    }

    public String getAnswerText() {
        return answerText;
    }

    public String getFaqEntryId() {
        return faqEntryId;
    }

    public String getAnsweredBy() {
        return answeredBy;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }

    public UUID getId() {
        return id;
    }

    public Topic getTopic() {
        return topic;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public QuestionStatus getStatus() {
        return status;
    }

    public ReportSource getSource() {
        return source;
    }

    public String getReporterName() {
        return reporterName;
    }

    public String getReporterOrgName() {
        return reporterOrgName;
    }

    public Long getReporterOrgId() {
        return reporterOrgId;
    }

    public String getReporterEmail() {
        return reporterEmail;
    }

    public String getUserSub() {
        return userSub;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDoneAt() {
        return doneAt;
    }
}
