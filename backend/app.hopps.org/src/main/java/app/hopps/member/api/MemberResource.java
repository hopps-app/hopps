package app.hopps.member.api;

import app.hopps.member.api.dto.CurrentOrganizationInput;
import app.hopps.member.api.dto.MyOrganizationResponse;
import app.hopps.member.api.dto.MyProfileResponse;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.member.model.MemberProfileInput;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.service.OrganizationMemberService;
import app.hopps.shared.security.AccessService;
import app.hopps.shared.security.OrganizationNotAccessibleException;
import app.hopps.shared.security.OrganizationResolver;
import app.hopps.shared.security.SecurityUtils;
import app.hopps.shared.validation.RestValidator;
import app.hopps.shared.validation.RestValidator.ValidationResult;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Validator;
import jakarta.ws.rs.BadRequestException;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Path("/member")
@Authenticated
public class MemberResource {

    private static final Logger LOG = LoggerFactory.getLogger(MemberResource.class);

    private final Validator validator;
    private final SecurityUtils securityUtils;
    private final AccessService accessService;
    private final OrganizationResolver organizationResolver;
    private final OrganizationMemberService organizationMemberService;

    @Inject
    public MemberResource(Validator validator, SecurityUtils securityUtils, AccessService accessService,
            OrganizationResolver organizationResolver, OrganizationMemberService organizationMemberService) {
        this.validator = validator;
        this.securityUtils = securityUtils;
        this.accessService = accessService;
        this.organizationResolver = organizationResolver;
        this.organizationMemberService = organizationMemberService;
    }

    @GET
    @Path("me")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyProfile", summary = "Get my profile", description = "Returns the current user's details, the organization this request acts in (path prefix /v/{slug}, otherwise the last selected one), and their role and permissions in it. `supportAccess` tells that they act there as a platform administrator rather than through a role of their own.")
    @APIResponse(responseCode = "200", description = "The current user's profile", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyProfileResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "User is not a member of any organization (code NO_ORGANIZATION_ACCESS)")
    public MyProfileResponse getMyProfile(@Context SecurityContext securityContext) {
        Member me = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);
        return MyProfileResponse.of(me, organization, accessService.permissions(me, organization),
                accessService.actsAsPlatformAdmin(me, organization));
    }

    @GET
    @Path("me/organizations")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyOrganizations", summary = "List my organizations", description = "Returns every organization the current user may act in, sorted by name, with their role in each. Organizations the user reaches as a manager of their association, without a membership, have no role and name the association in `viaVerband`. `current` marks the organization this request acts in (path prefix /v/{slug}, otherwise the last selected one); a manager without any membership who has not selected an organization yet gets the list with none marked. A platform administrator who acts in an organization through support access gets that organization in addition, marked with `supportAccess`; the organizations they could open are not listed.")
    @APIResponse(responseCode = "200", description = "The organizations of the current user", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = MyOrganizationResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "No member is linked to this account (code NO_ORGANIZATION_ACCESS), or the requested organization is not accessible (code ORGANIZATION_NOT_ACCESSIBLE)")
    public List<MyOrganizationResponse> getMyOrganizations(@Context SecurityContext securityContext) {
        Member me = securityUtils.getCurrentUser(securityContext);
        // A manager without any membership has no organization until they select one, and still lists theirs.
        Organization current = securityUtils.findUserOrganization(securityContext).orElse(null);
        Long currentId = current == null ? null : current.getId();
        List<Organization> organizations = new ArrayList<>(organizationResolver.accessibleOrganizations(me));
        // An organization opened through support access is not among the accessible ones (that would be all there
        // are); the one this request acts in is listed, so the app can show where the user is.
        if (current != null && organizations.stream().noneMatch(o -> o.getId().equals(currentId))) {
            organizations.add(current);
            organizations.sort(Comparator.comparing(Organization::getName, Collator.getInstance(Locale.GERMAN)));
        }
        return organizations.stream()
                .map(organization -> myOrganization(me, organization, currentId))
                .toList();
    }

    /**
     * The organization with the user's role there, or, without a membership, the association the organization belongs
     * to: the user can only reach it as a manager of that association or of one above it, or through support access.
     */
    private MyOrganizationResponse myOrganization(Member me, Organization organization, Long currentId) {
        Role role = me.getRole(organization).orElse(null);
        boolean current = organization.getId().equals(currentId);
        // Support access exists in the organization of the request only.
        boolean supportAccess = current && accessService.actsAsPlatformAdmin(me, organization);
        String viaVerband = role == null && !supportAccess && organization.getVerband() != null
                ? organization.getVerband().getSlug()
                : null;
        return new MyOrganizationResponse(
                organization.getSlug(),
                organization.getName(),
                role,
                current,
                viaVerband,
                supportAccess);
    }

    @DELETE
    @Path("me/organizations/{slug}")
    @Operation(operationId = "leaveMyOrganization", summary = "Leave an organization", description = "Ends the current user's membership in the organization. Their role there and their responsibility for its bommels go with it. Someone who leaves their last organization is removed from hopps entirely, unless they manage an association, and so is their login account at the identity provider if hopps created it. The last owner cannot leave, except in an organization of an association, whose managers act as its owners.")
    @APIResponse(responseCode = "204", description = "Membership ended")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "No member is linked to this account (code NO_ORGANIZATION_ACCESS)")
    @APIResponse(responseCode = "404", description = "The user has no membership in an organization with that slug")
    @APIResponse(responseCode = "409", description = "The user is the last owner of an organization without an association (code LAST_OWNER), or their role there comes from a group at the identity provider (code ROLE_FROM_IDENTITY_PROVIDER)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response leaveMyOrganization(@Context SecurityContext securityContext,
            @PathParam("slug") @Parameter(description = "The slug of the organization to leave") String slug) {
        Member me = securityUtils.getCurrentUser(securityContext);
        organizationMemberService.leaveOrganization(me, slug);
        return Response.noContent().build();
    }

    @PUT
    @Path("me/current-organization")
    @Transactional
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(operationId = "setMyCurrentOrganization", summary = "Select my current organization", description = "Stores the organization the current user acts in by default, when a request names none in the path prefix /v/{slug}.")
    @APIResponse(responseCode = "204", description = "Selection stored")
    @APIResponse(responseCode = "400", description = "The body is missing or the slug is blank")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "The user has no access to that organization (code ORGANIZATION_NOT_ACCESSIBLE)")
    public Response setMyCurrentOrganization(@Context SecurityContext securityContext,
            @Parameter(description = "The organization to select") @Valid @NotNull CurrentOrganizationInput input) {
        Member me = securityUtils.getCurrentUser(securityContext);
        Organization organization = organizationResolver.accessibleOrganizations(me)
                .stream()
                .filter(accessible -> accessible.getSlug().equals(input.slug()))
                .findFirst()
                .orElseThrow(() -> new OrganizationNotAccessibleException(input.slug()));
        me.setLastOrganization(organization);
        return Response.noContent().build();
    }

    @PUT
    @Path("me")
    @Transactional
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "updateMyProfile", summary = "Update my profile", description = "Changes the current user's name and phone number. A name left out keeps its value; an empty phone number removes it. The email address is managed by the sign-in service and cannot be changed here.")
    @APIResponse(responseCode = "200", description = "Profile updated", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyProfileResponse.class)))
    @APIResponse(responseCode = "400", description = "A name is blank, or the phone number is too long or contains other characters than digits, spaces and + ( ) / . -")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "User is not a member of any organization (code NO_ORGANIZATION_ACCESS)")
    public MyProfileResponse updateMyProfile(@Context SecurityContext securityContext,
            @Parameter(description = "The changed details") MemberProfileInput input) {
        Member me = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);

        if (input != null) {
            if (input.firstName() != null) {
                me.setFirstName(input.firstName().trim());
            }
            if (input.lastName() != null) {
                me.setLastName(input.lastName().trim());
            }
            String phoneNumber = input.phoneNumber() == null ? null : input.phoneNumber().trim();
            me.setPhoneNumber(phoneNumber == null || phoneNumber.isEmpty() ? null : phoneNumber);
        }

        Set<ConstraintViolation<Member>> violations = validator.validate(me);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .collect(Collectors.joining(", "));
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST).entity(message).build());
        }

        LOG.info("Member {} updated their profile", me.getEmail());
        return MyProfileResponse.of(me, organization, accessService.permissions(me, organization),
                accessService.actsAsPlatformAdmin(me, organization));
    }

    @POST
    @Path(("validate"))
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Validates the member input")
    @APIResponse(responseCode = "200", description = "Validation successful", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    @APIResponse(responseCode = "400", description = "Validation failed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    public ValidationResult validate(Member member) {

        ValidationResult result = RestValidator.forCandidate(member)
                .with(validator)
                .build();

        LOG.info("Validating member");

        if (result.isValid() == ValidationResult.Validity.INVALID) {
            Response response = Response.status(Response.Status.BAD_REQUEST).entity(result).build();
            throw new BadRequestException(response);
        }

        return result;
    }
}
