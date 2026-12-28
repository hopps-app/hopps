package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.api.dto.MyReportDetail;
import app.hopps.chatbot.hoppler.report.api.dto.MyReportItem;
import app.hopps.chatbot.hoppler.report.service.MyReportService;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.ws.rs.GET;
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

import java.util.List;
import java.util.UUID;

/**
 * "My reports": what a logged-in person sent to the team and what the team answered. Only the caller's own reports,
 * found by the account that sent them; an anonymous visitor has no list.
 */
@Path("/chat/reports/mine")
@Tag(name = "Hoppler reports")
@Authenticated
public class MyReportResource {

    private final SecurityIdentity identity;
    private final MyReportService reports;

    public MyReportResource(SecurityIdentity identity, MyReportService reports) {
        this.identity = identity;
        this.reports = reports;
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listMyReports", summary = "List the reports of the caller", description = "Returns the reports the logged-in caller sent, newest first, at most 50.")
    @APIResponse(responseCode = "200", description = "The reports", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyReportItem[].class)))
    @APIResponse(responseCode = "401", description = "Not logged in")
    public List<MyReportItem> list() {
        return reports.list(CallerIdentity.from(identity).sub());
    }

    @GET
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyReport", summary = "Show a report of the caller", description = "Returns the report with the answer of the team when it is a question that was answered.")
    @APIResponse(responseCode = "200", description = "The report", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyReportDetail.class)))
    @APIResponse(responseCode = "401", description = "Not logged in")
    @APIResponse(responseCode = "404", description = "There is no such report, or it belongs to someone else")
    public MyReportDetail get(@PathParam("id") @Parameter(description = "The report") UUID id,
            @QueryParam("lang") @Parameter(description = "Language of the answer: de or en, default de") String lang) {
        return reports.get(CallerIdentity.from(identity).sub(), id, "en".equalsIgnoreCase(lang) ? "en" : "de");
    }
}
