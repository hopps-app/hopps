package app.hopps.verband.api;

import app.hopps.member.domain.Member;
import app.hopps.organization.model.OrganizationInput;
import app.hopps.shared.security.SecurityUtils;
import app.hopps.shared.validation.NonUniqueConstraintViolation;
import app.hopps.verband.api.dto.MyVerbandResponse;
import app.hopps.verband.api.dto.NewManagerInput;
import app.hopps.verband.api.dto.NewVerbandInput;
import app.hopps.verband.api.dto.VerbandManagerResponse;
import app.hopps.verband.api.dto.VerbandOverviewResponse;
import app.hopps.verband.api.dto.VerbandRef;
import app.hopps.verband.api.dto.VerbandVereinResponse;
import app.hopps.verband.service.AlreadyManagerException;
import app.hopps.verband.service.LastManagerException;
import app.hopps.verband.service.VerbandManagerService;
import app.hopps.verband.service.VerbandService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The API for association managers: their associations, the overview of one, the organizations and sub-associations
 * they create there, and the managers they appoint and remove. Every association below one a person manages is theirs
 * too; any other association answers 404, the same as an unknown one. Only on installations with several organizations:
 * in single-tenant mode the whole path answers 404 ({@code TenancyRequestFilter}).
 */
@Path("/verbaende")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class VerbandResource {

    private static final String SLUG_DESCRIPTION = "Unique short name of the association";

    private static final String NO_ACCOUNT = "No hopps account is linked to the login (code NO_ORGANIZATION_ACCESS)";

    @Inject
    SecurityUtils securityUtils;

    @Inject
    VerbandService verbandService;

    @Inject
    VerbandManagerService verbandManagerService;

    @GET
    @Path("/mine")
    @Operation(operationId = "getMyVerbaende", summary = "List my associations", description = "Returns every association the current user manages, directly or as a sub-association of one they manage, sorted by name, each with the slug of the association above it.")
    @APIResponse(responseCode = "200", description = "The associations, possibly none", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = MyVerbandResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    public List<MyVerbandResponse> mine(@Context SecurityContext securityContext) {
        return verbandService.mine(currentUser(securityContext));
    }

    @GET
    @Path("/{slug}")
    @Operation(operationId = "getVerband", summary = "Get an association's overview", description = "Returns the association with the association above it, its sub-associations and its organizations, each with the names of its admins and its members' latest activity. Only for managers of the association or of one above it; opening it counts as taking up a pending appointment there.")
    @APIResponse(responseCode = "200", description = "The overview", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandOverviewResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = "No association with that slug that the current user manages")
    public VerbandOverviewResponse overview(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug) {
        return verbandService.overview(currentUser(securityContext), slug);
    }

    @POST
    @Path("/{slug}/vereine")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "createVerbandVerein", summary = "Create an organization in an association", description = "Creates an organization that belongs to the association, with the same details as POST /organization/my (name, slug, type and further details), and its root bommel. It has no members: the managers of the association act as its owners and invite its first admins. The current user does not become a member.")
    @APIResponse(responseCode = "201", description = "Organization created", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandVereinResponse.class)))
    @APIResponse(responseCode = "400", description = "Validation of fields failed, or the country is not supported")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = "No association with that slug that the current user manages")
    @APIResponse(responseCode = "409", description = "Slug already exists (conflictingFields contains slug)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response createOrganization(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Parameter(description = "The organization to create") OrganizationInput input) {
        Member caller = currentUser(securityContext);
        return created(() -> verbandService.createOrganization(caller, slug, requireBody(input)));
    }

    @POST
    @Path("/{slug}/unterverbaende")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "createUnterverband", summary = "Create a sub-association", description = "Creates an association below this one. Nobody is appointed for it: the managers of this association manage it too and may appoint its own managers.")
    @APIResponse(responseCode = "201", description = "Sub-association created", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandRef.class)))
    @APIResponse(responseCode = "400", description = "Name missing or longer than 255 characters, or the slug is not made of lowercase letters, digits and hyphens, or is reserved (mine)")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = "No association with that slug that the current user manages")
    @APIResponse(responseCode = "409", description = "Slug already exists (conflictingFields contains slug)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response createSubAssociation(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Parameter(description = "The sub-association to create") NewVerbandInput input) {
        Member caller = currentUser(securityContext);
        return created(() -> verbandService.createSubAssociation(caller, slug, requireBody(input)));
    }

    @GET
    @Path("/{slug}/managers")
    @Operation(operationId = "getVerbandManagers", summary = "List an association's managers", description = "Returns the people appointed as managers of the association itself, sorted by name; managers of the associations above it manage it too but are not listed. While an appointment is pending, the entry shows the name it went out under, the email in lowercase and the status of the email, like the member list of an organization.")
    @APIResponse(responseCode = "200", description = "The managers", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = VerbandManagerResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = "No association with that slug that the current user manages")
    public List<VerbandManagerResponse> managers(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug) {
        return verbandManagerService.list(currentUser(securityContext), slug);
    }

    @POST
    @Path("/{slug}/managers")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "appointVerbandManager", summary = "Appoint a manager", description = "Appoints a person as a manager of the association, by name and email, the same way a person is invited into an organization. A new address gets an account and the identity provider's invitation. A person who already has a hopps account keeps it: the appointment exists right away and hopps emails them a notice. A person whose account was never used gets the identity provider's invitation again. The answer is the same in all these cases: the entered name, the email in lowercase and the status of the email, INVITED if it went out, INVITATION_FAILED if not. No set-password link is ever returned. Only a person who manages this association already is answered differently, with 409 ALREADY_MANAGER.")
    @APIResponse(responseCode = "201", description = "Manager appointed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandManagerResponse.class)))
    @APIResponse(responseCode = "400", description = "A name is missing or the email is invalid")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = "No association with that slug that the current user manages")
    @APIResponse(responseCode = "409", description = "The person manages the association already (code "
            + AlreadyManagerException.CODE
            + "), or their address changed while the invitation went out (code INVITATION_CHANGED)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response appointManager(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Parameter(description = "The person to appoint") NewManagerInput input) {
        Member caller = currentUser(securityContext);
        return created(() -> verbandManagerService.appoint(caller, slug, requireBody(input)));
    }

    @DELETE
    @Path("/{slug}/managers/{memberId}")
    @Operation(operationId = "removeVerbandManager", summary = "Remove a manager", description = "Ends a person's appointment as a manager of the association; a manager may also end their own (leave). The association always keeps somebody who manages it, directly or through an association above it, so the last one stays (409 LAST_MANAGER); only the platform admin may remove them. A person left without any membership or appointment is removed from hopps, and so is their account at the identity provider if hopps created it.")
    @APIResponse(responseCode = "204", description = "Manager removed")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = "No association with that slug that the current user manages, or the person is not appointed for it")
    @APIResponse(responseCode = "409", description = "The person is the association's last manager (code "
            + LastManagerException.CODE + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response removeManager(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("memberId") @Parameter(description = "Member id of the manager to remove") long memberId) {
        verbandManagerService.remove(currentUser(securityContext), slug, memberId);
        return Response.noContent().build();
    }

    private Member currentUser(SecurityContext securityContext) {
        return securityUtils.getCurrentUser(securityContext);
    }

    static <T> T requireBody(T input) {
        if (input == null) {
            throw new BadRequestException("A request body is required");
        }
        return input;
    }

    /**
     * Answers 201 with what the action created; invalid fields as 400 with the violations, a taken slug as 409 with
     * {@code conflictingFields}, like registering an organization.
     */
    static Response created(Supplier<Object> action) {
        return respond(Response.Status.CREATED, action);
    }

    /**
     * Answers with the status and what the action returned; invalid fields as 400 with the violations, a taken slug as
     * 409 with {@code conflictingFields}, like registering an organization.
     */
    static Response respond(Response.Status status, Supplier<Object> action) {
        try {
            return Response.status(status).entity(action.get()).build();
        } catch (ConstraintViolationException e) {
            String message = e.getConstraintViolations()
                    .stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .collect(Collectors.joining(", "));
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST).entity(message).build());
        } catch (NonUniqueConstraintViolation.NonUniqueConstraintViolationException e) {
            Set<String> conflictingFields = e.getViolations()
                    .stream()
                    .map(NonUniqueConstraintViolation::field)
                    .collect(Collectors.toSet());
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("conflictingFields", conflictingFields))
                    .build();
        }
    }
}
