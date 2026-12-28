package app.hopps.chatbot.hoppler.forward.api.dto;

import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.Map;

@Schema(description = "How many questions there are for each topic")
public record AdminQuestionSummary(
        @Schema(description = "Only topics with at least one question", required = true) List<Cell> cells,
        @Schema(description = "Every status is present, also with 0", required = true) Map<QuestionStatus, Long> totalsByStatus,
        @Schema(description = "All reports matching the filters", required = true) long total) {

    @Schema(description = "The questions of one topic")
    public record Cell(@Schema(required = true) Topic topic, @Schema(required = true) long count) {
    }
}
