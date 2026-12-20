package app.hopps.chatbot.hoppler.conversation.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "A started conversation")
public record ConversationResponse(
        @Schema(description = "ID of the conversation", required = true) UUID id,
        @Schema(description = "Proof of ownership for anonymous callers, sent as header X-Hoppler-Conversation on every later call. Not set for logged-in callers.", nullable = true) String conversationToken) {
}
