package app.hopps.chatbot.org.service;

import app.hopps.chatbot.org.client.OrgReportsClient;
import app.hopps.chatbot.org.client.dto.OrgAttachment;
import app.hopps.chatbot.org.client.dto.OrgReportRequest;
import io.vertx.core.buffer.Buffer;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.resteasy.reactive.client.api.ClientMultipartForm;

import java.util.List;
import java.util.UUID;

/**
 * Hands reports and their screenshots to org, which stores them. A refusal of org (a broken limit, too many
 * screenshots) reaches the caller as the same HTTP status; a connection problem surfaces as an exception and ends in a
 * technical error for the person, who sends the report again.
 */
@ApplicationScoped
public class OrgReportGateway {

    private final OrgReportsClient client;

    public OrgReportGateway(@RestClient OrgReportsClient client) {
        this.client = client;
    }

    /** @return the id org gave the report */
    public UUID submit(OrgReportRequest request) {
        return client.submit(request).id();
    }

    public OrgAttachment upload(UUID conversationId, String uploadedBy, byte[] content) {
        ClientMultipartForm form = ClientMultipartForm.create()
                .attribute("conversationId", conversationId.toString(), null)
                .binaryFileUpload("file", "screenshot", Buffer.buffer(content), "application/octet-stream");
        if (uploadedBy != null && !uploadedBy.isBlank()) {
            form.attribute("uploadedBy", uploadedBy, null);
        }
        return client.upload(form);
    }

    /** The screenshots of the conversation that no report has taken yet, oldest first. */
    public List<UUID> unboundIds(UUID conversationId) {
        return client.listAttachments(conversationId);
    }

    public void deleteAttachment(UUID id, UUID conversationId) {
        client.deleteAttachment(id, conversationId);
    }
}
