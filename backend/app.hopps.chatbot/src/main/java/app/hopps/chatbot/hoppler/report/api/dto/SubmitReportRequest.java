package app.hopps.chatbot.hoppler.report.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "A report the person confirmed, or the plain form when Hoppler is not available")
public record SubmitReportRequest(
        @Schema(description = "The conversation the draft came from; empty for the plain form", nullable = true) UUID conversationId,
        @Schema(description = "What the report is about", required = true) ReportType type,
        @Schema(description = "Subject area", required = true) Topic topic,
        @Schema(description = "Short title, 3 to 140 characters", required = true) String title,
        @Schema(description = "What happened, up to 5000 characters", required = true) String description,
        @Schema(description = "Screenshots of the conversation, at most 3", nullable = true) List<UUID> attachmentIds,
        @Schema(description = "Contact of a website visitor. Ignored for logged-in callers", nullable = true) ReportContactRequest contact,
        @Schema(description = "Route, app version, browser and viewport; only the team sees it", nullable = true) Map<String, String> clientMeta,
        @Schema(description = "Hidden form field; a filled value marks a bot", nullable = true) String honeypot) {
}
