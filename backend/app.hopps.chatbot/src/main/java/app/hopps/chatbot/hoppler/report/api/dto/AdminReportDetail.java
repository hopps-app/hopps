package app.hopps.chatbot.hoppler.report.api.dto;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "A report with everything the team sees about it")
public record AdminReportDetail(@Schema(required = true) UUID id, @Schema(required = true) ReportType type,
        @Schema(required = true) Topic topic, @Schema(required = true) ReportStatus status,
        @Schema(required = true) ReportSource source, @Schema(required = true) String title,
        @Schema(required = true) String description, String reporterName, String reporterOrgName,
        @Schema(description = "Id of the Verein in hopps, empty when unknown") Long reporterOrgId,
        String reporterEmail,
        @Schema(description = "Route, app version, browser and viewport as JSON text, empty when none was sent") String clientMeta,
        @Schema(description = "Whether the transcript of the conversation still exists", required = true) boolean hasConversation,
        @Schema(required = true) Instant createdAt, @Schema(required = true) Instant updatedAt,
        @Schema(description = "When the report became done, empty while it is not") Instant doneAt,
        @Schema(required = true) List<Attachment> attachments, @Schema(required = true) List<StatusChange> history,
        @Schema(description = "The FAQ entry that answers a question, empty when it is not answered or answered by a text") String answerFaqEntryId,
        @Schema(description = "The answer of the team to a question, only for this question; empty when it is not answered or answered by a FAQ entry") String answerText,
        @Schema(description = "E-mail address of the team member who answered") String answeredBy,
        @Schema(description = "When the question was answered") Instant answeredAt) {

    @Schema(description = "A screenshot")
    public record Attachment(@Schema(required = true) UUID id, @Schema(required = true) String contentType,
            @Schema(required = true) long sizeBytes, @Schema(required = true) int width,
            @Schema(required = true) int height) {
    }

    @Schema(description = "A move from one status to another")
    public record StatusChange(@Schema(description = "Empty for the first status") ReportStatus fromStatus,
            @Schema(required = true) ReportStatus toStatus,
            @Schema(description = "E-mail address of the team member", required = true) String changedBy,
            @Schema(required = true) Instant changedAt) {
    }
}
