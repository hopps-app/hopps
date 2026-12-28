package app.hopps.report.api;

import app.hopps.report.api.dto.AttachmentCreatedResponse;
import app.hopps.report.service.AttachmentService;
import app.hopps.shared.security.OrganizationContext;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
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

/** The screenshots of a report of a logged-in person. They belong to the person until the report is sent. */
@Path("/reports/attachments")
@Tag(name = "Reports")
@Authenticated
public class ReportAttachmentResource {

    private final OrganizationContext context;
    private final AttachmentService attachments;

    public ReportAttachmentResource(OrganizationContext context, AttachmentService attachments) {
        this.context = context;
        this.attachments = attachments;
    }

    @POST
    @Blocking
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "uploadReportAttachment", summary = "Upload a screenshot", description = "Stores a PNG, JPEG or WebP screenshot of at most 5 MB for the next report of the logged-in person. The image is written again as PNG, which removes metadata, and scaled down to 2560 pixels on the longest edge. Screenshots no report takes are deleted after a day.")
    @APIResponse(responseCode = "201", description = "The screenshot is stored", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AttachmentCreatedResponse.class)))
    @APIResponse(responseCode = "400", description = "The file is missing, empty, larger than 5 MB or not a PNG, JPEG or WebP image")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "429", description = "Three screenshots are already waiting for a report")
    public AttachmentCreatedResponse upload(@RestForm("file") @Parameter(description = "The image") FileUpload file) {
        if (file == null) {
            throw new BadRequestException("file is required");
        }
        String sub = context.getCurrentMember().getKeycloakId();
        try {
            var attachment = attachments.add(null, sub, Files.readAllBytes(file.uploadedFile()));
            return new AttachmentCreatedResponse(attachment.getId(), attachment.getWidth(), attachment.getHeight());
        } catch (IOException e) {
            throw new BadRequestException("The file cannot be read");
        }
    }

    @DELETE
    @Path("/{id}")
    @Blocking
    @ResponseStatus(204)
    @Operation(operationId = "deleteReportAttachment", summary = "Remove a screenshot", description = "Removes a screenshot of the logged-in person that no report has taken yet.")
    @APIResponse(responseCode = "204", description = "The screenshot is removed")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "There is no such screenshot, it belongs to someone else, or it is part of a report already")
    public void remove(@PathParam("id") @Parameter(description = "The screenshot") UUID id) {
        attachments.remove(null, context.getCurrentMember().getKeycloakId(), id);
    }
}
