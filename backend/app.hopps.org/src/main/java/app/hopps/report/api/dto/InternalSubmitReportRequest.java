package app.hopps.report.api.dto;

import app.hopps.report.domain.ReportSource;
import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "A report the chatbot service forwards: a confirmed draft of Hoppler or a report of the website")
public record InternalSubmitReportRequest(
        @Schema(description = "What the report is about", required = true) ReportType type,
        @Schema(description = "Subject area", required = true) Topic topic,
        @Schema(description = "Short title, 3 to 140 characters", required = true) String title,
        @Schema(description = "What happened, up to 5000 characters", required = true) String description,
        @Schema(description = "Screenshots uploaded through the internal API before, at most 3", nullable = true) List<UUID> attachmentIds,
        @Schema(description = "The conversation of the chatbot service the draft came from", nullable = true) UUID conversationId,
        @Schema(description = "Where the contact data comes from", required = true) ReportSource source,
        @Schema(description = "Name of the sender", nullable = true) String name,
        @Schema(description = "E-mail address of the sender", nullable = true) String email,
        @Schema(description = "Name of the sender's organization", nullable = true) String organizationName,
        @Schema(description = "Id of the sender's organization in hopps", nullable = true) Long organizationId,
        @Schema(description = "Subject of the sender's token, for a logged-in sender", nullable = true) String userSub,
        @Schema(description = "Route, app version, browser and viewport; only the team sees it", nullable = true) Map<String, String> clientMeta) {
}
