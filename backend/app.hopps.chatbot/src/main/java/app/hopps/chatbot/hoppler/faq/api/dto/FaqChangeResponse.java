package app.hopps.chatbot.hoppler.faq.api.dto;

import app.hopps.chatbot.hoppler.faq.domain.FaqAction;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "One step in the history of a FAQ entry")
public record FaqChangeResponse(@Schema(required = true) FaqAction action,
        @Schema(description = "E-mail of the person, or faq.yaml for the import", required = true) String changedBy,
        @Schema(required = true) Instant changedAt,
        @Schema(description = "The entry before the change as JSON, empty for a new entry", nullable = true) String before,
        @Schema(description = "The entry after the change as JSON", nullable = true) String after) {
}
