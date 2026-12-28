package app.hopps.chatbot.hoppler.report.api.dto;

import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A report of the caller, as a row of the list")
public record MyReportItem(@Schema(required = true) UUID id, @Schema(required = true) ReportType type,
        @Schema(required = true) Topic topic, @Schema(required = true) ReportStatus status,
        @Schema(required = true) String title,
        @Schema(description = "The beginning of the description, on one line, for the list", required = true) String excerpt,
        @Schema(description = "Whether the team has answered the question", required = true) boolean answered,
        @Schema(required = true) Instant createdAt, @Schema(required = true) Instant updatedAt) {
}
