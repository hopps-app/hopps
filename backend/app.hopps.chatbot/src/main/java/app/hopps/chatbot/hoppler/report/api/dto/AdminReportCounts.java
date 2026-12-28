package app.hopps.chatbot.hoppler.report.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "What waits for the team, for the badge of the menu")
public record AdminReportCounts(
        @Schema(description = "Reports of any type that nobody has opened yet", required = true) long newReports,
        @Schema(description = "Forwarded questions that are not answered yet", required = true) long openQuestions) {
}
