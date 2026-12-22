package app.hopps.chatbot.hoppler.conversation.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "A message of the person to Hoppler")
public record SendMessageRequest(
        @Schema(description = "The question or message", required = true) String text,
        @Schema(description = "What the message is meant for, ASK when missing") MessageMode mode,
        @Schema(description = "Asks for a longer explanation instead of the stored FAQ answer, only with mode ASK") Boolean explain) {
}
