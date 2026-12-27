package app.hopps.chatbot.hoppler.question.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(description = "How often people ask about each topic, and how often Hoppler could not answer")
public record QuestionStats(
        @Schema(description = "Only topics that were asked about", required = true) List<TopicStats> topics) {

    @Schema(description = "The questions about one topic")
    public record TopicStats(@Schema(required = true) Topic topic,
            @Schema(description = "All questions", required = true) long questions,
            @Schema(description = "Questions Hoppler could not answer", required = true) long unanswered,
            @Schema(description = "Unanswered questions that were forwarded to the team as a report", required = true) long forwarded) {
    }
}
