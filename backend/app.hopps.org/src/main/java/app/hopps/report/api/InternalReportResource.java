package app.hopps.report.api;

import app.hopps.report.api.dto.AttachmentCreatedResponse;
import app.hopps.report.api.dto.InternalSubmitReportRequest;
import app.hopps.report.api.dto.ReportSubmittedResponse;
import app.hopps.report.model.ReportContact;
import app.hopps.report.model.ReportInput;
import app.hopps.report.service.AttachmentService;
import app.hopps.report.service.ReportService;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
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
import java.util.List;
import java.util.UUID;

/**
 * Called by the chatbot service only, never by the SPA: stores the reports of Hoppler and of the website, with their
 * screenshots. The chatbot service has checked rate limits and the honeypot for anonymous senders. Protected by the
 * internal API token (see {@code InternalApiFilter}); the path must not be routed from the public ingress.
 */
@Path("/internal/reports")
@PermitAll
@Tag(name = "Reports (internal)")
public class InternalReportResource {

    private final ReportService reports;
    private final AttachmentService attachments;
    private final ReportMetaJson meta;

    public InternalReportResource(ReportService reports, AttachmentService attachments, ReportMetaJson meta) {
        this.reports = reports;
        this.attachments = attachments;
        this.meta = meta;
    }

    @POST
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "internalSubmitReport", summary = "Store a report (chatbot only)", description = "Stores a confirmed draft of Hoppler or a report of the website. The contact data comes from the chatbot service, which took it from the token or from what the visitor gave.")
    @APIResponse(responseCode = "201", description = "The report is stored", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReportSubmittedResponse.class)))
    @APIResponse(responseCode = "400", description = "The type or topic is missing, or a limit is broken")
    @APIResponse(responseCode = "401", description = "Missing or wrong internal API token")
    public ReportSubmittedResponse submit(InternalSubmitReportRequest request) {
        if (request == null || request.type() == null || request.topic() == null || request.source() == null) {
            throw new BadRequestException("type, topic and source are required");
        }
        var contact = new ReportContact(request.source(), request.name(), request.email(),
                request.organizationName(), request.organizationId(), request.userSub());
        var input = new ReportInput(request.type(), request.topic(), request.title(), request.description(),
                request.attachmentIds(), request.conversationId(), meta.of(request.clientMeta()));
        return new ReportSubmittedResponse(reports.store(input, contact));
    }

    @POST
    @Path("/attachments")
    @Blocking
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "internalUploadReportAttachment", summary = "Store a screenshot of a conversation (chatbot only)", description = "Stores a screenshot for the conversation of the chatbot service. The same rules as for the app apply: PNG, JPEG or WebP of at most 5 MB, at most three waiting per conversation.")
    @APIResponse(responseCode = "201", description = "The screenshot is stored", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AttachmentCreatedResponse.class)))
    @APIResponse(responseCode = "400", description = "The file is missing, empty, too large or not an image")
    @APIResponse(responseCode = "401", description = "Missing or wrong internal API token")
    @APIResponse(responseCode = "429", description = "Three screenshots are already waiting for this conversation")
    public AttachmentCreatedResponse upload(
            @RestForm("conversationId") @Parameter(description = "The conversation of the chatbot service") UUID conversationId,
            @RestForm("uploadedBy") @Parameter(description = "The user sub of a logged-in sender; empty for an anonymous one") String uploadedBy,
            @RestForm("file") @Parameter(description = "The image") FileUpload file) {
        if (conversationId == null || file == null) {
            throw new BadRequestException("conversationId and file are required");
        }
        try {
            var attachment = attachments.add(conversationId,
                    uploadedBy == null || uploadedBy.isBlank() ? conversationId.toString() : uploadedBy,
                    Files.readAllBytes(file.uploadedFile()));
            return new AttachmentCreatedResponse(attachment.getId(), attachment.getWidth(), attachment.getHeight());
        } catch (IOException e) {
            throw new BadRequestException("The file cannot be read");
        }
    }

    @GET
    @Path("/attachments")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "internalListReportAttachments", summary = "The screenshots of a conversation that wait for a report (chatbot only)")
    @APIResponse(responseCode = "200", description = "The ids of the screenshots, oldest first")
    @APIResponse(responseCode = "401", description = "Missing or wrong internal API token")
    public List<UUID> list(
            @QueryParam("conversationId") @Parameter(description = "The conversation of the chatbot service") UUID conversationId) {
        if (conversationId == null) {
            throw new BadRequestException("conversationId is required");
        }
        return attachments.unboundIds(conversationId);
    }

    @DELETE
    @Path("/attachments/{id}")
    @Blocking
    @ResponseStatus(204)
    @Operation(operationId = "internalDeleteReportAttachment", summary = "Remove a screenshot of a conversation (chatbot only)")
    @APIResponse(responseCode = "204", description = "The screenshot is removed")
    @APIResponse(responseCode = "401", description = "Missing or wrong internal API token")
    @APIResponse(responseCode = "404", description = "There is no such screenshot for this conversation, or it is part of a report already")
    public void remove(@PathParam("id") @Parameter(description = "The screenshot") UUID id,
            @QueryParam("conversationId") @Parameter(description = "The conversation of the chatbot service") UUID conversationId) {
        if (conversationId == null) {
            throw new BadRequestException("conversationId is required");
        }
        attachments.remove(conversationId, null, id);
    }
}
