package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;

import java.util.List;
import java.util.UUID;

/**
 * Everything a {@link ReportKind} gets to draft and store a report. A kind never reaches into the chat service.
 *
 * @param transcript
 *            the conversation as text, without the system prompt and without name, e-mail or Verein
 * @param attachmentIds
 *            the screenshots uploaded in this conversation
 * @param clientMeta
 *            route, app version, browser and viewport as JSON, {@code null} when not sent
 */
public record ReportContext(UUID conversationId, ConversationChannel channel, String lang, String transcript,
        ReportContact contact, List<UUID> attachmentIds, String clientMeta) {

    public ReportContext {
        attachmentIds = attachmentIds == null ? List.of() : List.copyOf(attachmentIds);
    }
}
