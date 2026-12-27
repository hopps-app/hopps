package app.hopps.chatbot.hoppler.conversation.api.dto;

import app.hopps.chatbot.hoppler.report.kind.ReportDraft;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "The draft of a report, for the person to check before it is sent")
public record ReportDraftResponse(
        @Schema(description = "What the report is about", required = true) ReportType type,
        @Schema(description = "Subject area, one of the fixed codes", required = true) Topic topic,
        @Schema(description = "Short title", required = true) String title,
        @Schema(description = "What the person told, in short sentences", required = true) String description,
        @Schema(description = "Screenshots uploaded in this conversation", required = true) List<UUID> attachmentIds) {

    public static ReportDraftResponse of(ReportDraft draft) {
        return new ReportDraftResponse(draft.type(), draft.topic(), draft.title(), draft.description(),
                draft.attachmentIds());
    }
}
