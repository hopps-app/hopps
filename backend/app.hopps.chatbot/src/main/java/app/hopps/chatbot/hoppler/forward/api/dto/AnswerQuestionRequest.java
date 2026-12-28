package app.hopps.chatbot.hoppler.forward.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "How the team answers a forwarded question: by a FAQ entry or by a text, exactly one of them")
public record AnswerQuestionRequest(
        @Schema(description = "The active FAQ entry that answers the question; the entry stays as it is") String faqEntryId,
        @Schema(description = "An answer only for this question, 1 to 5000 characters") String text) {
}
