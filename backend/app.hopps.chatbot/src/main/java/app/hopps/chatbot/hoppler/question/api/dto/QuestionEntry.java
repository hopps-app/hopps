package app.hopps.chatbot.hoppler.question.api.dto;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "A question from the anonymous question log")
public record QuestionEntry(@Schema(required = true) long id, @Schema(required = true) ConversationChannel channel,
        @Schema(required = true) Topic topic, @Schema(required = true) AnswerKind kind,
        @Schema(description = "The FAQ entry that answered, only for kind FAQ") String faqId,
        @Schema(description = "The question as one neutral sentence", required = true) String summary,
        @Schema(required = true) boolean forwarded, @Schema(required = true) Instant createdAt) {

    @Schema(description = "One page of questions")
    public record Page(@Schema(required = true) List<QuestionEntry> items, @Schema(required = true) int page,
            @Schema(required = true) int size,
            @Schema(description = "Questions matching the filters on all pages", required = true) long total) {
    }
}
