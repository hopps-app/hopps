package app.hopps.report.model;

import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;

import java.util.List;
import java.util.UUID;

/**
 * A report as the person confirmed it.
 *
 * @param conversationId
 *            the conversation of the chatbot service the draft came from, {@code null} for the plain form
 * @param attachmentIds
 *            the screenshots, at most three
 * @param clientMeta
 *            route, app version, browser and viewport as JSON, {@code null} when not sent
 */
public record ReportInput(ReportType type, Topic topic, String title, String description, List<UUID> attachmentIds,
        UUID conversationId, String clientMeta) {

    public ReportInput {
        attachmentIds = attachmentIds == null ? List.of() : List.copyOf(attachmentIds);
    }
}
