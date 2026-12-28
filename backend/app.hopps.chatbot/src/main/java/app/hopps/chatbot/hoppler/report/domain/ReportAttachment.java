package app.hopps.chatbot.hoppler.report.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A screenshot. It belongs to the conversation first and to the report once that is stored. The conversation is gone
 * after the retention period, the screenshot stays with its report.
 */
@Entity
@Table(name = "report_attachment")
public class ReportAttachment {

    @Id
    private UUID id;

    @Column(name = "report_id")
    private UUID reportId;

    @Column(name = "conversation_id")
    private UUID conversationId;

    @Column(name = "storage_key", nullable = false)
    private String storageKey;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false)
    private int width;

    @Column(nullable = false)
    private int height;

    /** The user sub, or the conversation id for an anonymous upload. */
    @Column(name = "uploaded_by", nullable = false)
    private String uploadedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReportAttachment() {
    }

    public ReportAttachment(UUID conversationId, String storageKey, String contentType, long sizeBytes, int width,
            int height, String uploadedBy, Instant now) {
        this.id = UUID.randomUUID();
        this.conversationId = conversationId;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.width = width;
        this.height = height;
        this.uploadedBy = uploadedBy;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getReportId() {
        return reportId;
    }

    public void attachTo(UUID reportId) {
        this.reportId = reportId;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
