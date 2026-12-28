package app.hopps.report.domain;

import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * A report the person confirmed and sent to the team: a bug, a feature request or a complaint. The team of the platform
 * reads it in the admin API, the owner of an instance in the app.
 */
@Entity
@Table(name = "report")
public class Report {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Topic topic;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportStatus status;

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

    /**
     * The conversation with Hoppler the draft came from, a plain id of the chatbot service; empty for the plain form.
     */
    @Column(name = "conversation_id")
    private UUID conversationId;

    /** Route, app version, browser and viewport; only the team sees it. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "client_meta")
    private String clientMeta;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "done_at")
    private Instant doneAt;

    protected Report() {
    }

    public Report(ReportType type, Topic topic, String title, String description, ReportSource source,
            Instant now) {
        this.id = UUID.randomUUID();
        this.type = type;
        this.topic = topic;
        this.title = title;
        this.description = description;
        this.source = source;
        this.status = ReportStatus.NEW;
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

    public void setClientMeta(String clientMeta) {
        this.clientMeta = clientMeta;
    }

    /** Moves the report to {@code to}; {@code doneAt} is set while it is done and cleared when it is reopened. */
    public void changeStatus(ReportStatus to, Instant now) {
        this.status = to;
        this.updatedAt = now;
        this.doneAt = to == ReportStatus.DONE ? now : null;
    }

    public UUID getId() {
        return id;
    }

    public ReportType getType() {
        return type;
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

    public ReportStatus getStatus() {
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

    public String getClientMeta() {
        return clientMeta;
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
