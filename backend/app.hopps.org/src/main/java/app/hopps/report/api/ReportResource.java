package app.hopps.report.api;

import app.hopps.member.domain.Member;
import app.hopps.organization.domain.Organization;
import app.hopps.report.api.dto.MyReportDetail;
import app.hopps.report.api.dto.MyReportItem;
import app.hopps.report.api.dto.ReportSubmittedResponse;
import app.hopps.report.api.dto.SubmitReportRequest;
import app.hopps.report.domain.ReportSource;
import app.hopps.report.model.ReportContact;
import app.hopps.report.model.ReportInput;
import app.hopps.report.service.MyReportService;
import app.hopps.report.service.ReportService;
import app.hopps.shared.security.OrganizationContext;
import io.quarkus.security.Authenticated;
import io.smallrye.common.annotation.Blocking;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.util.List;
import java.util.UUID;

/**
 * Reports of a logged-in person to the team: sending one and reading their own. Contact data comes from the account,
 * never from the request.
 */
@Path("/reports")
@Tag(name = "Reports")
@Authenticated
public class ReportResource {

    private final OrganizationContext context;
    private final ReportService reports;
    private final MyReportService mine;
    private final ReportMetaJson meta;

    public ReportResource(OrganizationContext context, ReportService reports, MyReportService mine,
            ReportMetaJson meta) {
        this.context = context;
        this.reports = reports;
        this.mine = mine;
        this.meta = meta;
    }

    @POST
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "submitReport", summary = "Send a report to the team", description = "Stores a bug, a feature request or a complaint of the logged-in person. Name, e-mail address and organization come from the account. Screenshots are uploaded before through /reports/attachments and named by id.")
    @APIResponse(responseCode = "201", description = "The report is stored", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReportSubmittedResponse.class)))
    @APIResponse(responseCode = "400", description = "The type or topic is missing, or a limit is broken: title, description or screenshots")
    @APIResponse(responseCode = "401", description = "User not logged in")
    public ReportSubmittedResponse submit(SubmitReportRequest request) {
        if (request == null || request.type() == null || request.topic() == null) {
            throw new BadRequestException("type and topic are required");
        }
        Member member = context.getCurrentMember();
        Organization organization = context.getCurrentOrganization();
        var contact = new ReportContact(ReportSource.LOGIN, name(member), member.getEmail(),
                organization == null ? null : organization.getName(),
                organization == null ? null : organization.id, member.getKeycloakId());
        var input = new ReportInput(request.type(), request.topic(), request.title(), request.description(),
                request.attachmentIds(), null, meta.of(request.clientMeta()));
        return new ReportSubmittedResponse(reports.store(input, contact));
    }

    @GET
    @Path("/mine")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listMyReports", summary = "My reports", description = "Returns the reports the logged-in person sent, newest first, at most 50.")
    @APIResponse(responseCode = "200", description = "The reports", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = MyReportItem.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    public List<MyReportItem> list() {
        return mine.list(context.getCurrentMember().getKeycloakId());
    }

    @GET
    @Path("/mine/{id}")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyReport", summary = "One of my reports", description = "Returns a report of the logged-in person with its description and state.")
    @APIResponse(responseCode = "200", description = "The report", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyReportDetail.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "There is no such report, or it belongs to someone else")
    public MyReportDetail get(@PathParam("id") @Parameter(description = "The report") UUID id) {
        return mine.get(context.getCurrentMember().getKeycloakId(), id);
    }

    private static String name(Member member) {
        String first = member.getFirstName() == null ? "" : member.getFirstName().strip();
        String last = member.getLastName() == null ? "" : member.getLastName().strip();
        String name = (first + " " + last).strip();
        return name.isEmpty() ? null : name;
    }
}
