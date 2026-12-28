package app.hopps.chatbot.hoppler.faq.api.dto;

import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "An entry that asks almost the same as a typed text")
public record SimilarFaqResponse(@Schema(required = true) String id, @Schema(required = true) Topic topic,
        @Schema(required = true) String question,
        @Schema(description = "The question or variant of the entry that came closest", required = true) String phrase,
        @Schema(description = "Cosine similarity, 0 for nothing in common, 1 for the same meaning", required = true) double score) {
}
