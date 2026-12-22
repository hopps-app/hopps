package app.hopps.chatbot.hoppler.conversation.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "What Hoppler knows about the caller, for the greeting")
public record ChatContextResponse(
        @Schema(description = "True when the caller is not logged in", required = true) boolean anonymous,
        @Schema(description = "First name of the logged-in user, empty when the account has no name", nullable = true) String displayName,
        @Schema(description = "Name of the user's organization, empty without one", nullable = true) String organizationName) {
}
