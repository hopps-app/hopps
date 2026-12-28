package app.hopps.chatbot.hoppler.faq.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "A FAQ entry")
public record FaqEntryResponse(@Schema(required = true) String id, @Schema(required = true) Topic topic,
        @Schema(required = true) String question, @Schema(required = true) List<String> variants,
        @Schema(description = "Empty means all channels", required = true) List<ConversationChannel> channels,
        @Schema(required = true) String answerDe, @Schema(nullable = true) String answerEn,
        @Schema(description = "False when the entry is withdrawn", required = true) boolean active,
        @Schema(required = true) Instant createdAt, @Schema(required = true) Instant updatedAt,
        @Schema(description = "Who changed it last", required = true) String updatedBy) {
}
