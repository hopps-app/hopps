package app.hopps.chatbot.hoppler.conversation.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(description = "What Hoppler knows about the caller, for the greeting")
public record ChatContextResponse(
        @Schema(description = "True when the caller is not logged in", required = true) boolean anonymous,
        @Schema(description = "First name of the logged-in user, empty when the account has no name", nullable = true) String displayName,
        @Schema(description = "Name of the user's organization, empty without one", nullable = true) String organizationName,
        @Schema(description = "Kinds of reports the person can start, one tile each", required = true) List<ReportType> reportKinds,
        @Schema(description = "False when the language model does not answer, so the widget stays away", required = true) boolean answersAvailable) {
}
