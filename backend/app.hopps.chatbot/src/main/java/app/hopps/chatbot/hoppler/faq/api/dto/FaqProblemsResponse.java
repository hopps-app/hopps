package app.hopps.chatbot.hoppler.faq.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(description = "The rules a FAQ entry breaks")
public record FaqProblemsResponse(@Schema(description = "All problems in one text", required = true) String message,
        @Schema(description = "Each problem on its own, to show next to the field", required = true) List<String> problems) {
}
