package app.hopps.statistics.api;

import app.hopps.member.domain.Permission;
import app.hopps.organization.domain.Organization;
import app.hopps.shared.security.OrganizationContext;
import app.hopps.statistics.api.dto.BommelStatistics;
import app.hopps.statistics.api.dto.BommelStatisticsMap;
import app.hopps.statistics.api.dto.OrganizationStatistics;
import app.hopps.statistics.service.StatisticsService;
import io.quarkus.security.PermissionsAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

@Path("/statistics")
@Produces(MediaType.APPLICATION_JSON)
public class StatisticsResource {

    static final String ORGANIZATION_NOT_FOUND = "Organization not found";

    @Inject
    StatisticsService statisticsService;

    @Inject
    OrganizationContext organizationContext;

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/organizations/{orgId}")
    @Operation(summary = "Get organization statistics", description = "Returns aggregated statistics for the entire organization including total bommels, "
            +
            "receipts count, total income, total expenses, and balance")
    @APIResponse(responseCode = "200", description = "Organization statistics", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OrganizationStatistics.class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = "Not the organization of the request", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public OrganizationStatistics getOrganizationStatistics(
            @PathParam("orgId") @Parameter(description = "The organization ID") long orgId,
            @QueryParam("includeDrafts") @DefaultValue("false") @Parameter(description = "Whether to include draft transactions in the statistics") boolean includeDrafts) {
        requireCurrentOrganization(orgId);
        return statisticsService.getOrganizationStatistics(orgId, includeDrafts);
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/bommels/{bommelId}")
    @Operation(summary = "Get bommel statistics", description = "Returns statistics for a specific bommel including income, expenses, balance, "
            +
            "and receipt count. Optionally aggregates data from all child bommels.")
    @APIResponse(responseCode = "200", description = "Bommel statistics", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = BommelStatistics.class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "400", description = "A date is not in the format yyyy-MM-dd", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = "Bommel not found in the organization of the request", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public BommelStatistics getBommelStatistics(
            @PathParam("bommelId") @Parameter(description = "The bommel ID") long bommelId,
            @QueryParam("includeDrafts") @DefaultValue("false") @Parameter(description = "Whether to include draft transactions in the statistics") boolean includeDrafts,
            @QueryParam("aggregate") @DefaultValue("false") @Parameter(description = "Whether to aggregate statistics from all child bommels") boolean aggregate,
            @QueryParam("startDate") @Parameter(description = "Only transactions on or after this date (yyyy-MM-dd)") String startDate,
            @QueryParam("endDate") @Parameter(description = "Only transactions up to and including this date (yyyy-MM-dd)") String endDate) {
        return statisticsService.getBommelStatistics(bommelId, organizationContext.getCurrentOrganization(),
                includeDrafts, aggregate, startOf(startDate), endExclusive(endDate));
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/organizations/{orgId}/bommels")
    @Operation(summary = "Get statistics for all bommels in an organization", description = "Returns statistics for all bommels in the organization as a map. "
            +
            "Optionally aggregates data from child bommels for each entry.")
    @APIResponse(responseCode = "200", description = "Map of bommel statistics", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = BommelStatisticsMap.class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = "Not the organization of the request", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public BommelStatisticsMap getAllBommelStatistics(
            @PathParam("orgId") @Parameter(description = "The organization ID") long orgId,
            @QueryParam("includeDrafts") @DefaultValue("false") @Parameter(description = "Whether to include draft transactions in the statistics") boolean includeDrafts,
            @QueryParam("aggregate") @DefaultValue("false") @Parameter(description = "Whether to aggregate statistics from all child bommels") boolean aggregate,
            @QueryParam("startDate") @Parameter(description = "Only transactions on or after this date (yyyy-MM-dd)") String startDate,
            @QueryParam("endDate") @Parameter(description = "Only transactions up to and including this date (yyyy-MM-dd)") String endDate) {
        requireCurrentOrganization(orgId);
        return statisticsService.getAllBommelStatistics(orgId, includeDrafts, aggregate, startOf(startDate),
                endExclusive(endDate));
    }

    /**
     * The organization id in the path must be the one the request acts in; any other id is answered like an unknown
     * one, so it never shows whether a foreign organization exists.
     */
    private void requireCurrentOrganization(long orgId) {
        Organization current = organizationContext.getCurrentOrganization();
        if (current == null || current.getId() != orgId) {
            throw new NotFoundException(Response.status(Response.Status.NOT_FOUND)
                    .entity(ORGANIZATION_NOT_FOUND)
                    .type(MediaType.TEXT_PLAIN)
                    .build());
        }
    }

    private static Instant startOf(String date) {
        return date == null || date.isBlank() ? null : parse(date).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /** The end date is inclusive, so the period ends where the next day starts. */
    private static Instant endExclusive(String date) {
        return date == null || date.isBlank() ? null : parse(date).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static LocalDate parse(String date) {
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new BadRequestException("Dates must be given as yyyy-MM-dd");
        }
    }
}
