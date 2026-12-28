package app.hopps.chatbot.hoppler.forward.api.dto;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A forwarded question in the list of the team")
public record AdminQuestionItem(@Schema(required = true) UUID id,
        @Schema(required = true) Topic topic, @Schema(required = true) QuestionStatus status,
        @Schema(required = true) ReportSource source, @Schema(required = true) String title,
        @Schema(required = true) String description,
        @Schema(description = "Name of the person, empty when they gave none") String reporterName,
        @Schema(description = "Name of the Verein, empty when unknown") String reporterOrgName,
        @Schema(description = "E-mail address of the person, empty when they gave none") String reporterEmail,
        @Schema(required = true) Instant createdAt) {
}
