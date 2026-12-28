package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.report.api.dto.AttachmentCreatedResponse;
import app.hopps.chatbot.hoppler.report.service.AttachmentService;
import app.hopps.chatbot.hoppler.shared.ratelimit.HopplerLimits;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;

/**
 * Takes the screenshots of a report. They belong to the conversation until the report is sent. org stores them; this
 * service checks who may add one to the conversation and counts the uploads of anonymous callers.
 */
@Path("/chat/attachments")
@Tag(name = "Hoppler reports")
@PermitAll
public class AttachmentResource {

    private final SecurityIdentity identity;
    private final ConversationService conversations;
    private final AttachmentService attachments;
    private final HopplerLimits limits;

    public AttachmentResource(SecurityIdentity identity, ConversationService conversations,
            AttachmentService attachments, HopplerLimits limits) {
        this.identity = identity;
        this.conversations = conversations;
        this.attachments = attachments;
        this.limits = limits;
    }

    @POST
    @Blocking
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "uploadAttachment", summary = "Upload a screenshot", description = "Stores a PNG, JPEG or WebP screenshot of at most 5 MB for the conversation. The image is written again as PNG, which removes metadata, and scaled down to 2560 pixels on the longest edge. Anonymous callers send the conversation token as header X-Hoppler-Conversation.")
    @APIResponse(responseCode = "201", description = "The screenshot is stored", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AttachmentCreatedResponse.class)))
    @APIResponse(responseCode = "400", description = "The file is missing, empty, larger than 5 MB or not a PNG, JPEG or WebP image")
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    @APIResponse(responseCode = "404", description = "The conversation does not exist or does not belong to the caller")
    @APIResponse(responseCode = "429", description = "Too many uploads, or the conversation already holds 3 screenshots")
    public AttachmentCreatedResponse upload(
            @HeaderParam("X-Hoppler-Conversation") @Parameter(description = "Conversation token of an anonymous caller") String conversationToken,
            @RestForm("conversationId") @Parameter(description = "The conversation the screenshot belongs to") UUID conversationId,
            @RestForm("file") @Parameter(description = "The image") FileUpload file, @Context HttpServerRequest http) {
        if (conversationId == null || file == null) {
            throw new BadRequestException("conversationId and file are required");
        }
        CallerIdentity caller = CallerIdentity.from(identity);
        return store(conversations.requireOwned(conversationId, caller, conversationToken), caller, file, http);
    }

    private AttachmentCreatedResponse store(Conversation conversation, CallerIdentity caller, FileUpload file,
            HttpServerRequest http) {
        limits.checkUpload(caller, http.remoteAddress().host());
        if (file.size() > 5 * 1024 * 1024) {
            throw new BadRequestException("The file is larger than 5 MB");
        }
        try {
            var attachment = attachments.add(conversation, caller, Files.readAllBytes(file.uploadedFile()));
            return new AttachmentCreatedResponse(attachment.id(), attachment.width(), attachment.height());
        } catch (IOException e) {
            throw new BadRequestException("The file cannot be read");
        }
    }

    @DELETE
    @Path("/{id}")
    @Blocking
    @ResponseStatus(204)
    @Operation(operationId = "deleteAttachment", summary = "Remove a screenshot", description = "Removes a screenshot that no report has taken yet. Anonymous callers send the conversation token as header X-Hoppler-Conversation.")
    @APIResponse(responseCode = "204", description = "The screenshot is removed")
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    @APIResponse(responseCode = "404", description = "The screenshot or the conversation does not exist, does not belong to the caller, or the screenshot is part of a report already")
    public void remove(
            @HeaderParam("X-Hoppler-Conversation") @Parameter(description = "Conversation token of an anonymous caller") String conversationToken,
            @PathParam("id") @Parameter(description = "The screenshot") UUID id,
            @QueryParam("conversationId") @Parameter(description = "The conversation the screenshot belongs to") UUID conversationId) {
        if (conversationId == null) {
            throw new BadRequestException("conversationId is required");
        }
        Conversation conversation = conversations.requireOwned(conversationId, CallerIdentity.from(identity),
                conversationToken);
        attachments.remove(conversation, id);
    }
}
