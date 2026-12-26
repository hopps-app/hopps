package app.hopps.bommel.api;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.domain.TreeSearchBommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.member.repository.MemberRepository;
import app.hopps.shared.security.OrganizationContext;
import io.quarkus.runtime.configuration.ConfigUtils;
import io.quarkus.security.PermissionsAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import java.net.URI;
import java.util.List;
import java.util.Set;

@Path("/bommel")
public class BommelResource {
    public static final String BOMMEL_NOT_FOUND = BommelRepository.BOMMEL_NOT_FOUND;

    @Inject
    BommelRepository bommelRepo;

    @Inject
    MemberRepository memberRepository;

    @Inject
    SecurityContext securityContext;

    @Inject
    OrganizationContext organizationContext;

    // Auth is only disabled when in dev mode and auth has been disabled through the config property (see below)
    boolean authEnabled;

    public BommelResource(
            @ConfigProperty(name = "quarkus.security.auth.enabled-in-dev-mode", defaultValue = "true") boolean devModeAuthEnabled) {
        this.authEnabled = devModeAuthEnabled || !ConfigUtils.isProfileActive("dev");
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{id}/children")
    @Operation(summary = "Fetch the children of bommel")
    @APIResponse(responseCode = "200", description = "Children of bommel", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Bommel[].class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = BOMMEL_NOT_FOUND, content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public Set<Bommel> getBommelChildren(@PathParam("id") long id) {
        return findInCurrentOrganization(id).getChildren();
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{id}/children/recursive")
    @Operation(summary = "Fetch the children of bommel recursively")
    @APIResponse(responseCode = "200", description = "Recursive children of bommel", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TreeSearchBommel[].class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = BOMMEL_NOT_FOUND, content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public List<TreeSearchBommel> getBommelChildrenRecursive(@PathParam("id") long id) {
        return bommelRepo.getChildrenRecursive(findInCurrentOrganization(id));
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{id}")
    @Operation(summary = "Fetch a bommel by its id")
    @APIResponse(responseCode = "200", description = "Bommel found", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Bommel.class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = BOMMEL_NOT_FOUND, content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public Bommel getBommel(@PathParam("id") long id) {
        return findInCurrentOrganization(id);
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/root/{orgId}")
    @Operation(summary = "Fetch root-bommel for organization")
    @APIResponse(responseCode = "200", description = "Root-Bommel found", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Bommel.class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = BOMMEL_NOT_FOUND, content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public Bommel getRootBommel(@PathParam("orgId") long orgId) {
        isUserLoggedIn();
        // Another organization's id is answered like an unknown one.
        organizationContext.requireCurrentOrganization(orgId, BOMMEL_NOT_FOUND);
        return bommelRepo.getRootBommel(orgId).orElseThrow(BommelRepository::bommelNotFound);
    }

    @POST
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/")
    @Transactional
    @Operation(summary = "Create bommel", description = "Create bommel underneath a root-bommel, without the parent-bommel it will fail.")
    @APIResponse(responseCode = "201", description = "Bommel successfully created", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Bommel.class)))
    @APIResponse(responseCode = "400", description = "<li>Bommel has no parent, cannot create root-bommel <li>Parent bommel not found in the organization of the request <li>Responsible member is not a member of the organization of the request", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public Response createBommel(Bommel bommel) {
        if (bommel.getParent() == null || bommel.getParent().id == null) {
            throw new WebApplicationException(Response.status(Response.Status.BAD_REQUEST)
                    .entity("Bommel has no parent, cannot create root-bommel")
                    .build());
        }

        isUserLoggedIn();
        // The parent comes from the body: like other ids in bodies, a foreign or unknown one is a bad request (400).
        bommel.setParent(
                bommelRepo.findInOrganization(bommel.getParent().id, organizationContext.getCurrentOrganization()));
        bommel.setResponsibleMember(responsibleMemberInCurrentOrganization(bommel));

        Bommel insertBommel = bommelRepo.insertBommel(bommel);
        URI uri = URI.create("/bommel/" + insertBommel.id + "/children");
        return Response.created(uri).entity(insertBommel).build();
    }

    @PUT
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/{id}")
    @Transactional
    @Operation(summary = "Update bommel")
    @APIResponse(responseCode = "200", description = "Bommel successfully updated", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Bommel.class)))
    @APIResponse(responseCode = "400", description = "Responsible member is not a member of the organization of the request", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = BOMMEL_NOT_FOUND, content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public Bommel updateBommel(Bommel bommel, @PathParam("id") long id) {
        Bommel existingBommel = findInCurrentOrganization(id);
        bommel.setResponsibleMember(responsibleMemberInCurrentOrganization(bommel));

        existingBommel.merge(bommel);

        return existingBommel;
    }

    /**
     * Moves the bommel specified by id (first parameter) to the new parent (specified by newParentId)
     */
    @PUT
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/move/{id}/to/{newParentId}")
    @Transactional
    @Operation(summary = "Move a bommel underneath a different parent", description = "The new parent may be the current one, "
            + "which only changes the order among its siblings. With position the bommel is placed at that index among "
            + "the new siblings (0 is first, without the bommel itself), otherwise it goes last.")
    @APIResponse(responseCode = "200", description = "Bommel successfully moved", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Bommel.class)))
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized to move bommel", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = "<li>Bommel not found <li>New parent bommel not found (also if it belongs to another organization)", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public Bommel moveBommel(@PathParam("id") long id, @PathParam("newParentId") long newParentId,
            @QueryParam("position") @Parameter(description = "Index among the new siblings, 0 is first") Integer position) {
        Bommel base = findInCurrentOrganization(id);
        Bommel parent = findInCurrentOrganization(newParentId);

        return bommelRepo.moveBommel(base, parent, position);
    }

    @DELETE
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/{id}")
    @Transactional
    @Operation(summary = "Delete bommel")
    @APIResponse(responseCode = "204", description = "Bommel successfully deleted")
    @APIResponse(responseCode = "401", description = "User not logged in", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "403", description = "User not authorized", content = @Content(mediaType = MediaType.TEXT_PLAIN))
    @APIResponse(responseCode = "404", description = BOMMEL_NOT_FOUND, content = @Content(mediaType = MediaType.TEXT_PLAIN))
    public void deleteBommel(@PathParam("id") long id,
            @QueryParam("recursive") @DefaultValue("false") boolean recursive) {
        bommelRepo.deleteBommel(findInCurrentOrganization(id), recursive);
    }

    private void isUserLoggedIn() {
        var principal = securityContext.getUserPrincipal();

        if (principal == null && this.authEnabled) {
            throw new WebApplicationException("User is not logged in", Response.Status.UNAUTHORIZED);
        }
    }

    /**
     * Loads a bommel named in the path, as long as it belongs to the organization of the request. A bommel of another
     * organization is answered like an unknown one (404), so the answer never tells whether a foreign id exists. What
     * the user may do with it is checked by {@link PermissionsAllowed} on the endpoint.
     */
    private Bommel findInCurrentOrganization(long bommelId) throws WebApplicationException {
        isUserLoggedIn();
        return bommelRepo.findInOrganizationOrNotFound(bommelId, organizationContext.getCurrentOrganization());
    }

    /**
     * The responsible member comes from the request body: like other ids in bodies, only a member of the organization
     * of the request is accepted, anything else is a bad request (400). No member (or one without id) clears the field.
     */
    private Member responsibleMemberInCurrentOrganization(Bommel bommel) {
        Member requested = bommel.getResponsibleMember();
        if (requested == null || requested.id == null) {
            return null;
        }
        return memberRepository.findInOrganization(requested.id, organizationContext.getCurrentOrganization());
    }
}
