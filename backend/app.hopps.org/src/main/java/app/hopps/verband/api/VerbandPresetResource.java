package app.hopps.verband.api;

import app.hopps.category.service.ExtensionNotAllowedException;
import app.hopps.category.service.PresetLockedException;
import app.hopps.member.domain.Member;
import app.hopps.shared.security.SecurityUtils;
import app.hopps.verband.api.dto.VerbandCategoryGroupCreateRequest;
import app.hopps.verband.api.dto.VerbandCategoryGroupImportRequest;
import app.hopps.verband.api.dto.VerbandCategoryGroupImportResponse;
import app.hopps.verband.api.dto.VerbandCategoryGroupResponse;
import app.hopps.verband.api.dto.VerbandCategoryGroupUpdateRequest;
import app.hopps.verband.api.dto.VerbandCategoryImpactRequest;
import app.hopps.verband.api.dto.VerbandCategoryImpactResponse;
import app.hopps.verband.api.dto.VerbandCategoryValueUpdateRequest;
import app.hopps.verband.api.dto.VerbandCategoryValuesRequest;
import app.hopps.verband.service.PresetConflictException;
import app.hopps.verband.service.ReopenConfirmationRequiredException;
import app.hopps.verband.service.VerbandPresetService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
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

/**
 * The category groups an association presets for every organization below it. Each change is synced into the copies of
 * all organizations below at once, in one transaction; transactions keep their values either way. A sub-association
 * sees the presets of the associations above it and may extend them within their rule. Only for managers of the
 * association or of one above it; anyone else gets 404, as for an unknown association. Gone in single-tenant mode
 * ({@code TenancyRequestFilter}).
 */
@Path("/verbaende/{slug}/category-groups")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class VerbandPresetResource {

    private static final String SLUG_DESCRIPTION = "Unique short name of the association";

    private static final String NO_ACCOUNT = "No hopps account is linked to the login (code NO_ORGANIZATION_ACCESS)";

    private static final String NOT_FOUND = "No association with that slug that the current user manages, or no such preset or category that applies there";

    @Inject
    SecurityUtils securityUtils;

    @Inject
    VerbandPresetService verbandPresetService;

    @GET
    @Operation(operationId = "getVerbandCategoryGroups", summary = "List an association's category presets", description = "The category groups the association presets, and those of the associations above it (inherited: locked except for categories within their rule and a stricter rule), each with the categories that apply below this association, in tree order.")
    @APIResponse(responseCode = "200", description = "The presets, possibly none", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = VerbandCategoryGroupResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    public List<VerbandCategoryGroupResponse> list(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug) {
        return verbandPresetService.list(currentUser(securityContext), slug);
    }

    @POST
    @Operation(operationId = "createVerbandCategoryGroup", summary = "Create a category preset", description = "Creates a category group with its categories and extension rule, and copies it into every organization below the association, for the whole organization (from its root bommel). There it is locked: admins may hide its categories and add own ones within the rule. An own group of the same name stays as it is, with \"(alt)\" added to its name. A mandatory group needs confirmReopen when confirmed transactions in the organizations would be reset to draft.")
    @APIResponse(responseCode = "201", description = "Preset created", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandCategoryGroupResponse.class)))
    @APIResponse(responseCode = "400", description = "Name missing, or the categories are nested deeper than two levels")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "A preset of that name applies above or below already (code "
            + PresetConflictException.NAME_TAKEN + "), or confirmed transactions would be reset to draft (code "
            + ReopenConfirmationRequiredException.CODE
            + ", with affectedCount and organizationCount)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response create(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Valid @Parameter(description = "The preset to create") VerbandCategoryGroupCreateRequest request) {
        VerbandCategoryGroupResponse created = verbandPresetService.create(currentUser(securityContext), slug,
                VerbandResource.requireBody(request));
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @POST
    @Path("/import")
    @Operation(operationId = "importVerbandCategoryGroup", summary = "Import a category group as a preset", description = "Brings the export file of a category group into the association. If the file comes from a preset that applies here (its own or one from above, also exported from an organization's copy), the missing categories are added, like POST /{id}/values; existing categories and the preset's settings stay as they are. Otherwise a new preset is created from the file's name, mandatory flag and categories, with the given extension rule, and copied into every organization below, like POST. Whether a category is hidden is ignored.")
    @APIResponse(responseCode = "200", description = "Import done", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandCategoryGroupImportResponse.class)))
    @APIResponse(responseCode = "400", description = "Invalid or unsupported file, or the categories are nested deeper than two levels")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "A preset of that name applies above or below already (code "
            + PresetConflictException.NAME_TAKEN + "), the rule from above does not allow the new categories (code "
            + ExtensionNotAllowedException.CODE
            + "), a category exists already in this preset for another association (code "
            + PresetConflictException.VALUE_TAKEN + "), or confirmed transactions would be reset to draft (code "
            + ReopenConfirmationRequiredException.CODE
            + ", with affectedCount and organizationCount)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public VerbandCategoryGroupImportResponse importPreset(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @Valid @Parameter(description = "The export file and the settings of a new preset") VerbandCategoryGroupImportRequest request) {
        return verbandPresetService.importPreset(currentUser(securityContext), slug,
                VerbandResource.requireBody(request));
    }

    @PUT
    @Path("/{id}")
    @Operation(operationId = "updateVerbandCategoryGroup", summary = "Change a category preset", description = "Changes name, mandatory flag and extension rule of the association's own preset, in every organization below. A stricter rule leaves the own categories the organizations have already. For a preset from an association above, only a stricter rule than the one from above can be set, for the organizations below this association; name and mandatory flag are sent unchanged. Making the group mandatory needs confirmReopen when confirmed transactions would be reset to draft (see POST /{id}/impact).")
    @APIResponse(responseCode = "200", description = "Preset changed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandCategoryGroupResponse.class)))
    @APIResponse(responseCode = "400", description = "Name or rule missing, or the rule would be looser than the one from above")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "Name or mandatory flag of a preset from above (code "
            + PresetLockedException.CODE + "), a taken name (code " + PresetConflictException.NAME_TAKEN
            + "), or confirmed transactions would be reset to draft (code " + ReopenConfirmationRequiredException.CODE
            + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public VerbandCategoryGroupResponse update(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("id") @Parameter(description = "Id of the preset") long id,
            @Valid @Parameter(description = "The preset's new settings") VerbandCategoryGroupUpdateRequest request) {
        return verbandPresetService.update(currentUser(securityContext), slug, id,
                VerbandResource.requireBody(request));
    }

    @DELETE
    @Path("/{id}")
    @Operation(operationId = "withdrawVerbandCategoryGroup", summary = "Withdraw a category preset", description = "Withdraws the association's own preset. In the organizations the copies stay as their own groups with their own categories, so transactions keep their values; organizations joining later do not get it.")
    @APIResponse(responseCode = "204", description = "Preset withdrawn")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "The preset comes from an association above (code "
            + PresetLockedException.CODE + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response withdraw(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("id") @Parameter(description = "Id of the preset") long id) {
        verbandPresetService.withdraw(currentUser(securityContext), slug, id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/values")
    @Operation(operationId = "addVerbandCategoryValues", summary = "Add categories to a preset", description = "Adds categories on the top level or under a top-level category, in every organization below this association. Where an organization has an own category of the same text, that one becomes the preset one (moved under the preset parent if needed); its transactions keep it. Categories the preset has already are left as they are, a withdrawn one comes back. In a preset from above, what may be added follows the rule from above, and the categories go to the organizations below this association only.")
    @APIResponse(responseCode = "200", description = "Categories added", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandCategoryGroupResponse.class)))
    @APIResponse(responseCode = "400", description = "The parent is no top-level category of the preset, or a category with subcategories would get a parent")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "The rule from above does not allow the categories there (code "
            + ExtensionNotAllowedException.CODE
            + "), the category exists already in this preset for another association in the hierarchy (code "
            + PresetConflictException.VALUE_TAKEN
            + "), or a category that would get a parent has subcategories added by associations below (code "
            + PresetConflictException.SUBCATEGORIES_BELOW
            + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public VerbandCategoryGroupResponse addValues(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("id") @Parameter(description = "Id of the preset") long id,
            @Parameter(description = "The categories to add") VerbandCategoryValuesRequest request) {
        return verbandPresetService.addValues(currentUser(securityContext), slug, id,
                VerbandResource.requireBody(request));
    }

    @PUT
    @Path("/{id}/values/{valueId}")
    @Operation(operationId = "updateVerbandCategoryValue", summary = "Move a preset category", description = "Moves a category of this association's own in the hierarchy and sets whether it can be booked, in every organization below. Own subcategories an organization has under a category that gets a parent move along under that parent. Categories from an association above are locked.")
    @APIResponse(responseCode = "200", description = "Category changed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandCategoryGroupResponse.class)))
    @APIResponse(responseCode = "400", description = "The parent is no top-level category of the preset, or a category with subcategories would get a parent")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "The category comes from an association above (code "
            + PresetLockedException.CODE + "), the rule from above does not allow the new place (code "
            + ExtensionNotAllowedException.CODE
            + "), or the category would get a parent while associations below have added subcategories under it (code "
            + PresetConflictException.SUBCATEGORIES_BELOW
            + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public VerbandCategoryGroupResponse updateValue(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("id") @Parameter(description = "Id of the preset") long id,
            @PathParam("valueId") @Parameter(description = "Id of the category") long valueId,
            @Parameter(description = "The category's place and settings") VerbandCategoryValueUpdateRequest request) {
        return verbandPresetService.updateValue(currentUser(securityContext), slug, id, valueId,
                VerbandResource.requireBody(request));
    }

    @DELETE
    @Path("/{id}/values/{valueId}")
    @Operation(operationId = "withdrawVerbandCategoryValue", summary = "Withdraw a preset category", description = "Withdraws a category of this association's own, with its subcategories. The organizations keep them as their own, hidden categories, so transactions keep their values; organizations joining later do not get them.")
    @APIResponse(responseCode = "204", description = "Category withdrawn")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    @APIResponse(responseCode = "409", description = "The category comes from an association above (code "
            + PresetLockedException.CODE + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response withdrawValue(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("id") @Parameter(description = "Id of the preset") long id,
            @PathParam("valueId") @Parameter(description = "Id of the category") long valueId) {
        verbandPresetService.withdrawValue(currentUser(securityContext), slug, id, valueId);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/impact")
    @Operation(operationId = "getVerbandCategoryGroupImpact", summary = "Preview the re-draft impact of a preset", description = "How many confirmed transactions in the organizations below this association have no value for the preset and would be reset to draft if it became mandatory, and in how many organizations. Shown before saving the change with confirmReopen.")
    @APIResponse(responseCode = "200", description = "Impact preview", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandCategoryImpactResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = NO_ACCOUNT)
    @APIResponse(responseCode = "404", description = NOT_FOUND)
    public VerbandCategoryImpactResponse impact(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = SLUG_DESCRIPTION) String slug,
            @PathParam("id") @Parameter(description = "Id of the preset") long id,
            @Parameter(description = "The pending state") VerbandCategoryImpactRequest request) {
        return verbandPresetService.impact(currentUser(securityContext), slug, id,
                VerbandResource.requireBody(request));
    }

    private Member currentUser(SecurityContext securityContext) {
        return securityUtils.getCurrentUser(securityContext);
    }
}
