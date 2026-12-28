package app.hopps.chatbot.hoppler.forward.api.dto;

import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "The new status of a report")
public record UpdateQuestionStatusRequest(@Schema(required = true) QuestionStatus status) {
}
