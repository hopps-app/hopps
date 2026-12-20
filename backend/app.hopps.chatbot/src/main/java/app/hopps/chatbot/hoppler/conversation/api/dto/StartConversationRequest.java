package app.hopps.chatbot.hoppler.conversation.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "Request to start a conversation with Hoppler")
public record StartConversationRequest(
        @Schema(description = "Where the chat takes place", required = true) ConversationChannel channel,
        @Schema(description = "Language of the chat: de, en or uk. Defaults to de.", nullable = true, examples = "de") String lang) {
}
