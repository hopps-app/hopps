package app.hopps.chatbot.hoppler.forward.api.dto;

import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A report of the caller with what the person may see about it: no contact data of others, no team notes")
public record MyQuestionDetail(@Schema(required = true) UUID id,
        @Schema(required = true) Topic topic, @Schema(required = true) QuestionStatus status,
        @Schema(required = true) String title, @Schema(required = true) String description,
        @Schema(description = "The answer of the team to a question, in the language asked for; empty while there is none") String answer,
        @Schema(required = true) Instant createdAt, @Schema(required = true) Instant updatedAt,
        @Schema(description = "When the report became done, empty while it is not") Instant doneAt,
        @Schema(description = "When the team answered the question") Instant answeredAt) {
}
