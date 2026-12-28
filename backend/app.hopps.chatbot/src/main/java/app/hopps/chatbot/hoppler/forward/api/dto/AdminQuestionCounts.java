package app.hopps.chatbot.hoppler.forward.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "What waits for the team, for the badge of the menu")
public record AdminQuestionCounts(
        @Schema(description = "Questions that nobody has opened yet", required = true) long newQuestions,
        @Schema(description = "Forwarded questions that are not answered yet", required = true) long openQuestions) {
}
