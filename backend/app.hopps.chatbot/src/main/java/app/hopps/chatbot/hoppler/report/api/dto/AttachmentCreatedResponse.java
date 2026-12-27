package app.hopps.chatbot.hoppler.report.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "The screenshot is stored for the conversation")
public record AttachmentCreatedResponse(
        @Schema(description = "Id to send with the report", required = true) UUID id,
        @Schema(description = "Width in pixels after scaling", required = true) int width,
        @Schema(description = "Height in pixels after scaling", required = true) int height) {
}
