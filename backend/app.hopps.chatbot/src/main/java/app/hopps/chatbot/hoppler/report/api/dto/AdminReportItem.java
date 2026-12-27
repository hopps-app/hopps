package app.hopps.chatbot.hoppler.report.api.dto;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A report in the list of the team")
public record AdminReportItem(@Schema(required = true) UUID id, @Schema(required = true) ReportType type,
        @Schema(required = true) Topic topic, @Schema(required = true) ReportStatus status,
        @Schema(required = true) ReportSource source, @Schema(required = true) String title,
        @Schema(required = true) String description,
        @Schema(description = "Name of the person, empty when they gave none") String reporterName,
        @Schema(description = "Name of the Verein, empty when unknown") String reporterOrgName,
        @Schema(description = "E-mail address of the person, empty when they gave none") String reporterEmail,
        @Schema(description = "Number of screenshots", required = true) long attachmentCount,
        @Schema(required = true) Instant createdAt) {
}
