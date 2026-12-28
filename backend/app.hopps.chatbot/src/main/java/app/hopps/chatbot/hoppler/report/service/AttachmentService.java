package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import app.hopps.chatbot.org.client.dto.OrgAttachment;
import app.hopps.chatbot.org.service.OrgReportGateway;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

/**
 * The screenshots of a conversation. org stores them, checks them and writes them again as PNG; the chatbot service
 * only passes them on and asks which ones wait for a report.
 */
@ApplicationScoped
public class AttachmentService {

    private final OrgReportGateway org;

    public AttachmentService(OrgReportGateway org) {
        this.org = org;
    }

    /** The screenshots of the conversation that no report has taken yet, oldest first. */
    public List<UUID> unboundIds(UUID conversationId) {
        return org.unboundIds(conversationId);
    }

    /**
     * @throws jakarta.ws.rs.WebApplicationException
     *             with the status org answered: {@code 400} for a file that is empty, too large or not an image,
     *             {@code 429} when three screenshots wait already
     */
    public OrgAttachment add(Conversation conversation, CallerIdentity caller, byte[] bytes) {
        return org.upload(conversation.getId(), caller.isAuthenticated() ? caller.sub() : null, bytes);
    }

    /**
     * @throws jakarta.ws.rs.WebApplicationException
     *             {@code 404} when it does not exist, is not this conversation's or is part of a report already
     */
    public void remove(Conversation conversation, UUID attachmentId) {
        org.deleteAttachment(attachmentId, conversation.getId());
    }
}
