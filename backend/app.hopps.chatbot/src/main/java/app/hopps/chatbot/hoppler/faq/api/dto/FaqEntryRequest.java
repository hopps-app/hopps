package app.hopps.chatbot.hoppler.faq.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(description = "A FAQ entry as the team writes it")
public record FaqEntryRequest(
        @Schema(description = "Stable id, lower case words joined by hyphens. Optional when creating: without one the service makes a random id, which nobody has to know. Ignored when changing", nullable = true) String id,
        @Schema(required = true) Topic topic,
        @Schema(description = "The question as the person asks it", required = true) String question,
        @Schema(description = "Other ways to ask the same, help the router to match", nullable = true) List<String> variants,
        @Schema(description = "The channels the entry is offered in; empty means all", nullable = true) List<ConversationChannel> channels,
        @Schema(description = "The answer in German, sent word for word", required = true) String answerDe,
        @Schema(description = "The answer in English", nullable = true) String answerEn) {
}
