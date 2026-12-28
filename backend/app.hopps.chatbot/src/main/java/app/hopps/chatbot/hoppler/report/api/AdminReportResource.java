package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.api.dto.AdminReportCounts;
import app.hopps.chatbot.hoppler.report.api.dto.AdminReportDetail;
import app.hopps.chatbot.hoppler.report.api.dto.AnswerReportRequest;
import app.hopps.chatbot.hoppler.report.api.dto.AdminReportPage;
import app.hopps.chatbot.hoppler.report.api.dto.AdminReportSummary;
import app.hopps.chatbot.hoppler.report.api.dto.UpdateReportStatusRequest;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.report.service.AdminReportService;
import app.hopps.chatbot.hoppler.report.service.AnswerService;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/** The reports for the hopps team, in the admin app. Only the realm role {@code admin} may call it. */
@Path("/admin/reports")
@Tag(name = "Hoppler admin reports")
@RolesAllowed(CallerIdentity.ADMIN_ROLE)
public class AdminReportResource {

    private static final int SIZE_MAX = 100;

    private final SecurityIdentity identity;
    private final AdminReportService service;
    private final AnswerService answers;

    public AdminReportResource(SecurityIdentity identity, AdminReportService service, AnswerService answers) {
        this.identity = identity;
        this.service = service;
        this.answers = answers;
    }

    @GET
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listReports", summary = "List the reports", description = "Returns one page of the reports matching the filters, newest first unless sorted otherwise.")
    @APIResponse(responseCode = "200", description = "The page", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminReportPage.class)))
    @APIResponse(responseCode = "400", description = "The page, the size or the sort is not valid")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public AdminReportPage list(@BeanParam AdminReportQuery query,
            @QueryParam("page") @DefaultValue("0") @Parameter(description = "Index of the page, counted from 0") int page,
            @QueryParam("size") @DefaultValue("25") @Parameter(description = "Reports per page, 1 to 100") int size,
            @QueryParam("sort") @DefaultValue("createdAt,desc") @Parameter(description = "Field and direction, for example createdAt,desc. Fields: createdAt, type, topic, status, title, reporterOrgName") String sort) {
        if (page < 0 || size < 1 || size > SIZE_MAX) {
            throw new BadRequestException("page must be 0 or more and size 1 to " + SIZE_MAX);
        }
        String[] parts = sort.split(",");
        boolean ascending = parts.length == 2 && parts[1].equalsIgnoreCase("asc");
        boolean directionOk = parts.length == 1 || (parts.length == 2
                && (parts[1].equalsIgnoreCase("asc") || parts[1].equalsIgnoreCase("desc")));
        if (!directionOk || !ReportRepository.SORTABLE.contains(parts[0])) {
            throw new BadRequestException("Cannot sort by " + sort);
        }
        return service.list(query.toFilter(), parts[0], ascending, page, size);
    }

    @GET
    @Path("/summary")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "summarizeReports", summary = "Count the reports by type and topic", description = "Returns how many reports match the filters for each type and topic, and how many are in each status.")
    @APIResponse(responseCode = "200", description = "The counts", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminReportSummary.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public AdminReportSummary summary(@BeanParam AdminReportQuery query) {
        return service.summary(query.toFilter());
    }

    @GET
    @Path("/counts")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "countOpenReports", summary = "Count what waits for the team", description = "Returns how many reports nobody has opened yet and how many forwarded questions are not answered, for the badge of the menu.")
    @APIResponse(responseCode = "200", description = "The counts", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminReportCounts.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public AdminReportCounts counts() {
        return answers.counts();
    }

    @GET
    @Path("/export.csv")
    @Blocking
    @Produces("text/csv; charset=UTF-8")
    @Operation(operationId = "exportReports", summary = "Export the reports as CSV", description = "Returns all reports matching the filters as a CSV file for Excel: UTF-8 with a byte order mark, semicolon as delimiter.")
    @APIResponse(responseCode = "200", description = "The CSV file", content = @Content(mediaType = "text/csv", schema = @Schema(type = org.eclipse.microprofile.openapi.annotations.enums.SchemaType.STRING)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public Response export(@BeanParam AdminReportQuery query) {
        String csv = service.exportCsv(query.toFilter());
        String name = "hoppler-meldungen-" + LocalDate.now(ZoneOffset.UTC) + ".csv";
        return Response.ok(csv)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .build();
    }

    @GET
    @Path("/{id}")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getReport", summary = "Show a report", description = "Returns the report with the contact data, the screenshots and the status history.")
    @APIResponse(responseCode = "200", description = "The report", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminReportDetail.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The report does not exist")
    public AdminReportDetail get(@PathParam("id") @Parameter(description = "The report") UUID id) {
        return service.detail(id);
    }

    @PATCH
    @Path("/{id}/status")
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "updateReportStatus", summary = "Change the status of a report", description = "Moves the report to the given status. Every move is allowed, also back to new. The history keeps who moved it.")
    @APIResponse(responseCode = "200", description = "The report with its new status", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminReportDetail.class)))
    @APIResponse(responseCode = "400", description = "The status is missing or unknown")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The report does not exist")
    public AdminReportDetail updateStatus(@PathParam("id") @Parameter(description = "The report") UUID id,
            UpdateReportStatusRequest request) {
        if (request == null || request.status() == null) {
            throw new BadRequestException("status is required");
        }
        return service.changeStatus(id, request.status(), caller());
    }

    @POST
    @Path("/{id}/answer")
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "answerReport", summary = "Answer a forwarded question", description = "Answers a report of type QUESTION by an active FAQ entry (faqEntryId, the entry stays as it is) or by a text only for this question (text), exactly one of them. The report becomes done; who answered and when is kept and the status change is written to the history. A new FAQ entry or a new variant is written through the FAQ endpoints before.")
    @APIResponse(responseCode = "200", description = "The answered report", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminReportDetail.class)))
    @APIResponse(responseCode = "400", description = "Both or none of faqEntryId and text is given, the text is too long, the FAQ entry is withdrawn, or the report is no question")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The report or the FAQ entry does not exist")
    @APIResponse(responseCode = "409", description = "The question is already answered (code ALREADY_ANSWERED)")
    public AdminReportDetail answer(@PathParam("id") @Parameter(description = "The report") UUID id,
            AnswerReportRequest request) {
        if (request == null) {
            throw new BadRequestException("faqEntryId or text is required");
        }
        return answers.answer(id, request.faqEntryId(), request.text(), caller());
    }

    @DELETE
    @Path("/{id}")
    @Blocking
    @ResponseStatus(204)
    @Operation(operationId = "deleteReport", summary = "Delete a report", description = "Deletes a report the team does not want, with its screenshots and its history.")
    @APIResponse(responseCode = "204", description = "The report is deleted")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The report does not exist")
    public void delete(@PathParam("id") @Parameter(description = "The report") UUID id) {
        service.delete(id, caller());
    }

    @GET
    @Path("/{id}/attachments/{attachmentId}")
    @Blocking
    @Operation(operationId = "getReportAttachment", summary = "Show a screenshot of a report", description = "Streams the image. It is not cached.")
    @APIResponse(responseCode = "200", description = "The image", content = @Content(mediaType = "image/png", schema = @Schema(type = org.eclipse.microprofile.openapi.annotations.enums.SchemaType.STRING, format = "binary")))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The report or the screenshot does not exist, or the screenshot belongs to another report")
    public Response attachment(@PathParam("id") @Parameter(description = "The report") UUID id,
            @PathParam("attachmentId") @Parameter(description = "The screenshot") UUID attachmentId) {
        var image = service.openAttachment(id, attachmentId);
        var response = Response.ok(image.file().content(), image.contentType())
                .header(HttpHeaders.CACHE_CONTROL,
                        "private, no-store");
        if (image.file().size() >= 0) {
            response.header(HttpHeaders.CONTENT_LENGTH, image.file().size());
        }
        return response.build();
    }

    /** E-mail of the caller, for the history and the log; the subject when the token has none. */
    private String caller() {
        CallerIdentity caller = CallerIdentity.from(identity);
        return caller.email() != null ? caller.email() : String.valueOf(caller.sub());
    }
}
