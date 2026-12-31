package app.hopps.verband.api;

import app.hopps.verband.api.dto.AdminVerbandDetail;
import app.hopps.verband.api.dto.AdminVerbandInput;
import app.hopps.verband.api.dto.AdminVerbandRow;
import app.hopps.verband.api.dto.AdminVerbandUpdateInput;
import app.hopps.verband.api.dto.NewManagerInput;
import app.hopps.verband.api.dto.VerbandManagerResponse;
import app.hopps.verband.api.dto.VerbandSupportAccessTicket;
import app.hopps.verband.service.AlreadyInVerbandException;
import app.hopps.verband.service.AlreadyManagerException;
import app.hopps.verband.service.OwnerNotActiveException;
import app.hopps.verband.service.PresetConflictException;
import app.hopps.verband.service.VerbandAdminService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import java.util.List;

/**
 * The platform admin's API for associations: creating and moving them, appointing and removing their managers, and
 * attaching and detaching organizations. Requires the realm {@code admin} role; the platform admin needs no hopps
 * account. Only on installations with several organizations: in single-tenant mode everything under {@code /admin}
 * answers 404 ({@code TenancyRequestFilter}).
 */
@Path("/admin/verbaende")
@RolesAllowed("admin")
@Produces(MediaType.APPLICATION_JSON)
public class AdminVerbandResource {

    private static final String SLUG_DESCRIPTION = "Unique short name of the association";
    private static final String NOT_ADMIN = "User is not an admin";
    private static final String NOT_LOGGED_IN = "User not logged in";
    private static final String NO_ASSOCIATION = "No association with that slug";

    @Inject
    VerbandAdminService verbandAdminService;

    @Inject
    JsonWebToken jwt;

    @GET
    @Operation(operationId = "listAdminVerbaende", summary = "List associations", description = "Returns every association, sorted by name, with the slug of the association above it and how many organizations and managers it has itself.")
    @APIResponse(responseCode = "200", description = "The associations, possibly none", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = AdminVerbandRow.class)))
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    public List<AdminVerbandRow> list() {
        return verbandAdminService.list();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "createAdminVerband", summary = "Create an association", description = "Creates an association at the top or below another one. Nobody is appointed for it yet: the managers of the associations above it manage it, and the platform admin appoints its first manager.")
    @APIResponse(responseCode = "201", description = "Association created", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminVerbandDetail.class)))
    @APIResponse(responseCode = "400", description = "Name missing or longer than 255 characters, the slug is not made of lowercase letters, digits and hyphens or is reserved (mine), or there is no association with the parent's slug")
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "409", description = "Slug already exists (conflictingFields contains slug)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response create(@Parameter(description = "The association to create") AdminVerbandInput input) {
        return VerbandResource.created(() -> verbandAdminService.create(VerbandResource.requireBody(input)));
    }

    @GET
    @Path("/{slug}")
    @Operation(operationId = "getAdminVerband", summary = "Get an association", description = "Returns the association with the association above it, its sub-associations, its managers (with the status of their appointment, like the member list of an organization) and its organizations.")
    @APIResponse(responseCode = "200", description = "The association", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminVerbandDetail.class)))
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = NO_ASSOCIATION)
    public AdminVerbandDetail detail(@PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug) {
        return verbandAdminService.detail(slug);
    }

    @POST
    @Path("/{slug}/support-access")
    @Operation(operationId = "openVerbandAsSupport", summary = "Open an association for support access", description = "Records that the calling administrator opens the association, and returns its slug for the member app to open at /verband/{slug}. Administrators (realm role admin) may manage every association like its managers under their own login, without being appointed: see its overview, create organizations and sub-associations, appoint and remove managers, and maintain its category presets. This call is the recorded way in. It also makes sure hopps knows the administrator as a person, without any membership or appointment, as opening an organization does.")
    @APIResponse(responseCode = "200", description = "Opening recorded", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandSupportAccessTicket.class)))
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = NO_ASSOCIATION)
    @APIResponse(responseCode = "409", description = "The administrator cannot become a hopps person: the account has no e-mail address (code SUPPORT_ACCOUNT_WITHOUT_EMAIL), or the address belongs to a person under another login (code SUPPORT_ACCOUNT_EMAIL_IN_USE)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public VerbandSupportAccessTicket openForSupport(
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug) {
        return verbandAdminService.openForSupport(slug, jwt);
    }

    @PUT
    @Path("/{slug}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "updateAdminVerband", summary = "Rename or move an association", description = "Gives the association a new name and moves it below another association, or to the top without a parent. The slug, managers and organizations stay. The managers of the associations above its new place manage it from then on, those above its old place no longer. It can never be moved below itself or one of its own sub-associations.")
    @APIResponse(responseCode = "200", description = "Association changed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminVerbandDetail.class)))
    @APIResponse(responseCode = "400", description = "Name missing or longer than 255 characters, no association with the parent's slug, or the parent is the association itself or one below it")
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = NO_ASSOCIATION)
    @APIResponse(responseCode = "409", description = "A category preset of the association or one below it has the name of one that applies at the new place (code "
            + PresetConflictException.NAME_TAKEN
            + "); nothing was changed", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response update(@PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Parameter(description = "The new name and parent") AdminVerbandUpdateInput input) {
        return VerbandResource.respond(Response.Status.OK,
                () -> verbandAdminService.update(slug, VerbandResource.requireBody(input)));
    }

    @POST
    @Path("/{slug}/managers")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "appointAdminVerbandManager", summary = "Appoint a manager", description = "Appoints a person as a manager of the association, by name and email, the same way a manager appoints one (POST /verbaende/{slug}/managers): a new address gets an account and the identity provider's invitation, a person with a hopps account gets a notice from hopps, one whose account was never used gets the invitation again, and the answer is the same in all these cases. The notice names nobody as the one who appointed them. No set-password link is ever returned.")
    @APIResponse(responseCode = "201", description = "Manager appointed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandManagerResponse.class)))
    @APIResponse(responseCode = "400", description = "A name is missing or the email is invalid")
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = NO_ASSOCIATION)
    @APIResponse(responseCode = "409", description = "The person manages the association already (code "
            + AlreadyManagerException.CODE
            + "), or their address changed while the invitation went out (code INVITATION_CHANGED)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response appointManager(@PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Parameter(description = "The person to appoint") NewManagerInput input) {
        return VerbandResource
                .created(() -> verbandAdminService.appointManager(slug, VerbandResource.requireBody(input)));
    }

    @DELETE
    @Path("/{slug}/managers/{memberId}")
    @Operation(operationId = "removeAdminVerbandManager", summary = "Remove a manager", description = "Ends a person's appointment as a manager of the association, also that of its last manager. A person left without any membership or appointment is removed from hopps, and so is their account at the identity provider if hopps created it.")
    @APIResponse(responseCode = "204", description = "Manager removed")
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = "No association with that slug, or the person is not appointed for it")
    public Response removeManager(@PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("memberId") @Parameter(description = "Member id of the manager to remove") long memberId) {
        verbandAdminService.removeManager(slug, memberId);
        return Response.noContent().build();
    }

    @POST
    @Path("/{slug}/organizations/{organizationId}")
    @Operation(operationId = "attachAdminVerbandOrganization", summary = "Attach an organization", description = "Attaches an existing organization to the association. The association's managers act as its owners from then on, so its owners become admins; nobody can be made an owner there any more. Attaching it to the association it belongs to already changes nothing.")
    @APIResponse(responseCode = "204", description = "Organization attached")
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = "No association with that slug, or no organization with that id")
    @APIResponse(responseCode = "409", description = "The organization belongs to another association (code "
            + AlreadyInVerbandException.CODE + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response attachOrganization(@PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("organizationId") @Parameter(description = "Id of the organization, as in /admin/organizations") long organizationId) {
        verbandAdminService.attach(slug, organizationId);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{slug}/organizations/{organizationId}")
    @Operation(operationId = "detachAdminVerbandOrganization", summary = "Detach an organization", description = "Detaches an organization from the association. Without the association's managers it needs an owner of its own: the given member becomes its owner. Only a member who works in the organization already (active membership, listed as ownerCandidates) can.")
    @APIResponse(responseCode = "204", description = "Organization detached")
    @APIResponse(responseCode = "400", description = "No new owner given, the person is no member of the organization, or their membership is not active yet (code "
            + OwnerNotActiveException.CODE + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    @APIResponse(responseCode = "401", description = NOT_LOGGED_IN)
    @APIResponse(responseCode = "403", description = NOT_ADMIN)
    @APIResponse(responseCode = "404", description = "No association with that slug, or the organization does not belong to it")
    public Response detachOrganization(@PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("organizationId") @Parameter(description = "Id of the organization, as in /admin/organizations") long organizationId,
            @QueryParam("newOwnerMemberId") @Parameter(description = "Member id of the member who becomes the organization's owner", required = true) Long newOwnerMemberId) {
        verbandAdminService.detach(slug, organizationId, newOwnerMemberId);
        return Response.noContent().build();
    }
}
