package app.hopps.chatbot.hoppler.conversation.api.dto;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "Last event of an answer")
public record MessageDoneResponse(
        @Schema(description = "How Hoppler answered") AnswerKind kind,
        @Schema(description = "The FAQ entry, only for kind FAQ", nullable = true) String faqId) {
}
