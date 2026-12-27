package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;

import java.util.List;
import java.util.UUID;

/** What the person gets to check before anything is sent. Nothing of it is stored yet. */
public record ReportDraft(ReportType type, Topic topic, String title, String description,
        List<UUID> attachmentIds) {

    public ReportDraft {
        attachmentIds = attachmentIds == null ? List.of() : List.copyOf(attachmentIds);
    }
}
