package app.hopps.chatbot.org.client.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A report for org to store. {@code source} is {@code LOGIN} or {@code WEBSITE}; the contact data comes from the token
 * of a logged-in sender or from what the website visitor gave.
 */
public record OrgReportRequest(String type, String topic, String title, String description, List<UUID> attachmentIds,
        UUID conversationId, String source, String name, String email, String organizationName, Long organizationId,
        String userSub, Map<String, String> clientMeta) {
}
