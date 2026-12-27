package app.hopps.chatbot.hoppler.conversation.api.dto;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(description = "Last event of an answer")
public record MessageDoneResponse(
        @Schema(description = "How Hoppler answered") AnswerKind kind,
        @Schema(description = "The FAQ entry, only for kind FAQ", nullable = true) String faqId,
        @Schema(description = "Answers to offer as cards, at most four, report mode only", required = true) List<String> choices,
        @Schema(description = "The report to check, only for kind REPORT_DRAFT", nullable = true) ReportDraftResponse report,
        @Schema(description = "The kind of report to offer, only for kind REPORT_SUGGESTION", nullable = true) ReportType suggest) {
}
