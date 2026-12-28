package app.hopps.organization.api;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.organization.api.dto.OrganizationMemberResponse;
import app.hopps.organization.domain.Currency;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.model.MemberRoleInput;
import app.hopps.organization.model.MemberUpdateInput;
import app.hopps.organization.model.NewMemberInput;
import app.hopps.organization.model.NewOrganizationInput;
import app.hopps.organization.model.AssistantSettingsInput;
import app.hopps.organization.model.OrganizationInput;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.CurrencyLockedException;
import app.hopps.organization.service.OrganizationCreationService;
import app.hopps.organization.service.OrganizationCurrencyService;
import app.hopps.organization.service.OrganizationLogoService;
import app.hopps.organization.service.OrganizationMemberService;
import app.hopps.organization.service.RegistrationNotifier;
import app.hopps.shared.altcha.AltchaFailedException;
import app.hopps.shared.altcha.AltchaService;
import app.hopps.shared.infrastructure.storage.StoredFileNotFoundException;
import app.hopps.shared.security.AccessService;
import app.hopps.shared.security.OrganizationResolver;
import app.hopps.shared.security.SecurityUtils;
import app.hopps.shared.validation.NonUniqueConstraintViolation;
import app.hopps.shared.validation.RestValidator;
import app.hopps.shared.validation.RestValidator.ValidationResult;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.verband.api.dto.VerbandAccessResponse;
import app.hopps.verband.service.VerbandService;
import io.quarkus.security.Authenticated;
import io.quarkus.security.PermissionsAllowed;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Path("/organization")
public class OrganizationResource {

    private static final Logger LOG = LoggerFactory.getLogger(OrganizationResource.class);

    @Inject
    Validator validator;

    @Inject
    OrganizationCreationService organizationCreationService;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    OrganizationResolver organizationResolver;

    @Inject
    OrganizationLogoService logoService;

    @Inject
    SecurityUtils securityUtils;

    @Inject
    OrganizationMemberService organizationMemberService;

    @Inject
    AccessService accessService;

    @Inject
    OrganizationCurrencyService organizationCurrencyService;

    @Inject
    JsonWebToken jwt;

    @Inject
    AltchaService altchaService;

    @Inject
    RegistrationNotifier registrationNotifier;

    @Inject
    VerbandService verbandService;

    @Inject
    TenancyService tenancyService;

    @GET
    @Path("{slug}")
    @Authenticated
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Get organization", description = "Retrieves the details of an organization the current user may act in, using its unique slug identifier: one they are a member of, or one they reach as a manager of its association (or of one above it). Other organizations are not visible: their slugs answer 404 just like unknown ones.")
    @APIResponse(responseCode = "200", description = "Organization retrieved successfully", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "403", description = "No hopps account is linked to the login (code NO_ORGANIZATION_ACCESS)")
    @APIResponse(responseCode = "404", description = "Organization not found for provided slug")
    public Response getOrganizationBySlug(@Context SecurityContext securityContext, @PathParam("slug") String slug) {
        Organization organization = accessibleOrganizationBySlug(securityContext, slug);
        if (organization == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(organization).build();
    }

    /**
     * The organization with {@code slug} if the caller may act in it, else null. Organizations are not browsable by
     * slug: one the caller has no access to looks exactly like an unknown one.
     */
    private Organization accessibleOrganizationBySlug(SecurityContext securityContext, String slug) {
        Member member = securityUtils.getCurrentUser(securityContext);
        return organizationRepository.find("slug", slug)
                .firstResultOptional()
                .filter(organization -> organizationResolver.canAccess(member, organization))
                .orElse(null);
    }

    @GET
    @Path("/my")
    @Authenticated
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Get my organization", description = "Retrieves the details of the organization this request acts in (path prefix /v/{slug}, otherwise the last selected one, otherwise the one of the oldest membership). The current user may act in an organization they are a member of, or in one they reach as a manager of its association (or of one above it). A logged-in account without either gets 403 with code NO_ORGANIZATION_ACCESS, as does a manager without a membership who has not selected an organization yet; a prefix naming an organization the user may not act in gets 403 with code ORGANIZATION_NOT_ACCESSIBLE.")
    @APIResponse(responseCode = "200", description = "Own organization retrieved successfully", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "403", description = "User may act in no organization, or has none selected (code NO_ORGANIZATION_ACCESS), or the prefix names one they may not act in (code ORGANIZATION_NOT_ACCESSIBLE)")
    public Organization getMyOrganization(@Context SecurityContext securityContext) {
        return organizationCurrencyService.withCurrencyLock(securityUtils.getUserOrganization(securityContext));
    }

    @GET
    @Path("/my/verband-access")
    @Authenticated
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyVerbandAccess", summary = "Get who reaches my organization through its association", description = "Returns the association the organization this request acts in belongs to, and the names of the managers of that association and of the associations above it: they act as the organization's owners without being members. Visible to every member, so everyone sees who has access; they cannot be removed in the organization. Without an association, verband is null and the list is empty.")
    @APIResponse(responseCode = "200", description = "The association and its managers, or none", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = VerbandAccessResponse.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "User may act in no organization (code NO_ORGANIZATION_ACCESS), or the prefix names one they may not act in (code ORGANIZATION_NOT_ACCESSIBLE)")
    public VerbandAccessResponse getMyVerbandAccess(@Context SecurityContext securityContext) {
        Organization organization = securityUtils.getUserOrganization(securityContext);
        // A single-tenant installation has no associations.
        return tenancyService.isSingle() ? VerbandAccessResponse.NONE : verbandService.accessTo(organization);
    }

    @PUT
    @Path("/my/assistant")
    @PermissionsAllowed(Permission.Names.MANAGE_ASSISTANT)
    @Transactional
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Switch the assistant on or off", description = "Offers the assistant Hoppler to the members of the current user's organization, or withdraws it. Owners and board members may do this; the other organization details stay with the owners.")
    @APIResponse(responseCode = "200", description = "Setting saved", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "400", description = "hopplerEnabled is missing", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "The role of the user may not change this setting")
    public Response updateMyAssistant(@Context SecurityContext securityContext, AssistantSettingsInput input) {
        if (input == null || input.hopplerEnabled() == null) {
            throw new BadRequestException("hopplerEnabled is required");
        }
        Organization organization = securityUtils.getUserOrganization(securityContext);
        organization.setHopplerEnabled(input.hopplerEnabled());
        organizationRepository.persist(organization);
        return Response.ok(organizationCurrencyService.withCurrencyLock(organization)).build();
    }

    @PUT
    @Path("/my")
    @PermissionsAllowed(Permission.Names.MANAGE_ORGANIZATION)
    @Transactional
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Update my organization", description = "Updates the details of the current user's organization. Fields like name, address, website, and type can be changed. The currency can only be changed while the organization has no transactions and no bank accounts; afterwards a different currency is rejected with 409 and code CURRENCY_LOCKED.")
    @APIResponse(responseCode = "200", description = "Organization updated successfully", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "400", description = "Validation of fields failed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "Organization not found for user")
    @APIResponse(responseCode = "409", description = "Currency change rejected because transactions or bank accounts exist (code "
            + CurrencyLockedException.CODE + ")")
    public Response updateMyOrganization(@Context SecurityContext securityContext, OrganizationInput input) {
        Organization organization = securityUtils.getUserOrganization(securityContext);

        if (input.name() != null) {
            organization.setName(input.name());
            organization.getRootBommel().setName(input.name());
        }
        if (input.type() != null) {
            organization.setType(input.type());
        }
        if (input.website() != null) {
            organization.setWebsite(input.website());
        }
        if (input.profilePicture() != null) {
            organization.setProfilePicture(input.profilePicture());
        }
        if (input.address() != null) {
            organization.setAddress(input.address());
        }
        if (input.foundingDate() != null) {
            organization.setFoundingDate(input.foundingDate());
        }
        if (input.registrationCourt() != null) {
            organization.setRegistrationCourt(input.registrationCourt());
        }
        if (input.registrationNumber() != null) {
            organization.setRegistrationNumber(input.registrationNumber());
        }
        if (input.country() != null) {
            requireSupportedCountry(input.country());
            organization.setCountry(input.country());
        }
        if (input.taxNumber() != null) {
            organization.setTaxNumber(input.taxNumber());
        }
        if (input.email() != null) {
            organization.setEmail(input.email());
        }
        if (input.phoneNumber() != null) {
            organization.setPhoneNumber(input.phoneNumber());
        }
        if (input.autoAnalyzeDocuments() != null) {
            organization.setAutoAnalyzeDocuments(input.autoAnalyzeDocuments());
        }
        organizationCurrencyService.changeCurrency(organization, input.currency());

        organizationRepository.persist(organization);
        organizationRepository.flush();

        LOG.info("Successfully updated organization: {}", organization.getSlug());
        return Response.ok(organizationCurrencyService.withCurrencyLock(organization)).build();
    }

    @POST
    @Path("/my/logo")
    @PermissionsAllowed(Permission.Names.MANAGE_ORGANIZATION)
    @Transactional
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Upload my organization's logo", description = "Uploads the logo of the current user's organization and replaces a previously uploaded one. Accepts PNG and JPEG (at least 256x256 px) or SVG, up to 2 MB.")
    @APIResponse(responseCode = "200", description = "Logo uploaded successfully", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "400", description = "No file provided, or the image is unreadable or smaller than 256x256 px")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "Organization not found for user")
    @APIResponse(responseCode = "413", description = "Logo is larger than 2 MB")
    @APIResponse(responseCode = "415", description = "Unsupported file type, only PNG, JPEG and SVG are allowed")
    public Organization uploadMyLogo(@Context SecurityContext securityContext,
            @RestForm("file") FileUpload file) {
        Organization organization = securityUtils.getUserOrganization(securityContext);

        logoService.upload(organization, file);
        organizationRepository.persist(organization);
        organizationRepository.flush();

        LOG.info("Successfully uploaded logo for organization: {}", organization.getSlug());
        return organization;
    }

    @GET
    @Path("/my/logo")
    @Authenticated
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    @Operation(summary = "Download my organization's logo", description = "Returns the raw logo image of the current user's organization.")
    @APIResponse(responseCode = "200", description = "Logo image")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "Organization has no logo, or the stored image is gone")
    public Response downloadMyLogo(@Context SecurityContext securityContext) {
        Organization organization = securityUtils.getUserOrganization(securityContext);
        if (!organization.hasLogo()) {
            throw new NotFoundException("Organization has no logo");
        }

        try {
            // The stream is handed to JAX-RS, which closes it once the entity has been written.
            return Response.ok(logoService.download(organization).content())
                    .header("Content-Type", organization.getLogoContentType())
                    .build();
        } catch (StoredFileNotFoundException e) {
            // The key is on the organization but the object is gone (e.g. ephemeral local storage was reset). Return a
            // clean 404 instead of leaking a 500 with internal storage details.
            LOG.warn("Logo missing in storage for organization {}: key={}", organization.getSlug(),
                    organization.getLogoKey());
            throw new NotFoundException("Logo is no longer available in storage");
        }
    }

    @POST
    @Path("/my")
    @Authenticated
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Create my organization", description = "Creates a new organization and links it to the already-authenticated user (found or created by their Keycloak id) — without provisioning a new Keycloak user. The organization becomes the user's current one; users who belong to other organizations already may create further ones. On a single-tenant installation this is the initial setup for an existing account, allowed only while no organization exists (afterwards 403, code SETUP_COMPLETE). When the operator reserved the setup for an owner account (HOPPS_SETUP_OWNER_EMAIL), only the account with that email may do it; anyone else gets 403, code SETUP_NOT_ALLOWED.")
    @APIResponse(responseCode = "201", description = "Organization created and linked to the current user", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "400", description = "Validation of fields failed")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "Single-tenant installation that already has its organization (code SETUP_COMPLETE), or whose setup is reserved for an owner account with a different email (code SETUP_NOT_ALLOWED)")
    @APIResponse(responseCode = "409", description = "Slug already exists")
    public Response createMyOrganization(OrganizationInput input) {
        requireSupportedCountry(input.country());
        Organization organization = input.toOrganization();

        String keycloakId = jwt.getSubject();
        String email = firstNonBlank(jwt.getClaim("email"), jwt.getName());
        String firstName = firstNonBlank(jwt.getClaim("given_name"), jwt.getClaim("preferred_username"),
                localPart(email), "Konto");
        String lastName = firstNonBlank(jwt.getClaim("family_name"), "-");

        try {
            organizationCreationService.createOrganizationForCurrentUser(organization, keycloakId, email, firstName,
                    lastName);
        } catch (ConstraintViolationException e) {
            LOG.warn("Validation failed for organization creation: {}", e.getMessage());
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST).entity(e.getMessage()).build());
        } catch (NonUniqueConstraintViolation.NonUniqueConstraintViolationException e) {
            LOG.warn("Uniqueness constraint violation: {}", e.getMessage());
            Set<String> conflictingFields = e.getViolations()
                    .stream()
                    .map(NonUniqueConstraintViolation::field)
                    .collect(Collectors.toSet());
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("conflictingFields", conflictingFields))
                    .build();
        }

        LOG.info("Successfully created organization for current user: {}", organization.getSlug());
        registrationNotifier.organizationRegistered(organization,
                new RegistrationNotifier.ContactPerson(firstName, lastName, email));
        return Response.status(Response.Status.CREATED).entity(organization).build();
    }

    /** Returns the first non-null, non-blank value, or {@code null} if none. */
    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    /** The part of an email address before the {@code @}, used as a fallback first name. */
    private static String localPart(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : email;
    }

    @GET
    @Path("{slug}/members")
    @Authenticated
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Get organization members", description = "Retrieves the members of an organization the current user may act in (as a member, or as a manager of its association), using its unique slug identifier, each with their role in it, ordered by role (owner, board, treasurer, reader, auditor) and then by name. Other organizations' slugs answer 404.")
    @APIResponse(responseCode = "200", description = "Members retrieved successfully", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = OrganizationMemberResponse.class)))
    @APIResponse(responseCode = "403", description = "No hopps account is linked to the login (code NO_ORGANIZATION_ACCESS)")
    @APIResponse(responseCode = "404", description = "Organization not found for provided slug")
    public Response getOrganizationMembersBySlug(@Context SecurityContext securityContext,
            @PathParam("slug") String slug) {
        Organization organization = accessibleOrganizationBySlug(securityContext, slug);
        if (organization == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(organization.getMembers()
                .stream()
                .map(member -> OrganizationMemberResponse.of(member, organization))
                .sorted(OrganizationMemberResponse.BY_ROLE_THEN_NAME)
                .toList())
                .build();
    }

    @POST
    @PermitAll
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Create a new organization", description = "Registers a new organization together with its owner account. The request needs a solved ALTCHA challenge (see GET /public/altcha/challenge) in `altcha`; it is checked before anything else, so an unsolved request learns nothing about existing emails or slugs. On a single-tenant installation this is the one-time initial setup: it works while no organization exists and answers 403 (code SETUP_COMPLETE) afterwards. When the operator reserved the setup for an owner account (HOPPS_SETUP_OWNER_EMAIL), this sign-up is closed (403, code SETUP_NOT_ALLOWED) and the owner does the setup with POST /organization/my after logging in.")
    @APIResponse(responseCode = "201", description = "Organization created successfully", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = Organization.class)))
    @APIResponse(responseCode = "400", description = "Validation of fields failed, or the ALTCHA challenge is missing, invalid, expired or already used (code "
            + AltchaFailedException.CODE
            + ")", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    @APIResponse(responseCode = "403", description = "Single-tenant installation that is already set up (code SETUP_COMPLETE), or whose setup is reserved for a configured owner account (code SETUP_NOT_ALLOWED)")
    @APIResponse(responseCode = "409", description = "Email or slug already exists", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response create(NewOrganizationInput input) {
        altchaService.requireSolved(input.altcha());
        requireSupportedCountry(input.organization().country());
        Organization organization = input.toOrganization();
        Member owner = input.toOwner();

        try {
            organizationCreationService.createOrganization(organization, owner, input.newPassword());
        } catch (ConstraintViolationException e) {
            LOG.warn("Validation failed for organization creation: {}", e.getMessage());
            throw new BadRequestException(
                    Response.status(Response.Status.BAD_REQUEST)
                            .entity(e.getMessage())
                            .build());
        } catch (NonUniqueConstraintViolation.NonUniqueConstraintViolationException e) {
            LOG.warn("Uniqueness constraint violation: {}", e.getMessage());
            Set<String> conflictingFields = e.getViolations()
                    .stream()
                    .map(NonUniqueConstraintViolation::field)
                    .collect(Collectors.toSet());
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("conflictingFields", conflictingFields))
                    .build();
        }

        LOG.info("Successfully created organization: {}", organization.getSlug());
        registrationNotifier.organizationRegistered(organization,
                new RegistrationNotifier.ContactPerson(owner.getFirstName(), owner.getLastName(), owner.getEmail()));
        return Response.status(Response.Status.CREATED)
                .entity(organization)
                .build();
    }

    @POST
    @Path("/my/members")
    @PermissionsAllowed(Permission.Names.MANAGE_MEMBERS)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "addOrganizationMember", summary = "Add a member to my organization", description = "Adds a person to the current user's organization with the given role (ADMIN for the board, TREASURER or VIEWER; OWNER to appoint a further owner; TREASURER if none is given) and gives them access to the app. Needs the MANAGE_MEMBERS permission, and MANAGE_OWNERS for the owner role. With Keycloak, an account is provisioned and Keycloak emails them an invitation link in which they set their own password. With Authentik, an existing account for that email is linked: if it was never used, Authentik emails it the set-password link; if its person logs in with it already, hopps emails them a notice. Otherwise an account is created and Authentik emails the link, or, without a mail server, the returned member carries it as setupLink for the inviting admin to pass on. The link is only handed out on an installation with a single organization (tenancy mode single); with several organizations an invitation that could not be emailed is INVITATION_FAILED without a link. A person who already has a hopps account (from another organization) keeps it: they become a member right away and hopps emails them a notice instead. The answer is the same in both cases, so it does not tell whether the person had an account: the entered name, the role, and the status of the email, INVITED if it went out, INVITATION_FAILED if not (the account exists either way). Until the person first works in the organization, the entry carries no phone number or position. Only a person who already belongs to this organization is answered differently, with 409 ALREADY_MEMBER.")
    @APIResponse(responseCode = "201", description = "Member added to the organization", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OrganizationMemberResponse.class)))
    @APIResponse(responseCode = "400", description = "Validation of fields failed, or a role that cannot be given (also the owner role in an organization of an association, whose managers act as its owners)")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "The current user may not manage members, or not owners when the owner role was given")
    @APIResponse(responseCode = "404", description = "Organization not found for user")
    @APIResponse(responseCode = "409", description = "The person already belongs to the organization (code ALREADY_MEMBER), or their address changed while the invitation went out (code INVITATION_CHANGED)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response addMemberToMyOrganization(@Context SecurityContext securityContext,
            @Parameter(description = "The person to add") NewMemberInput input) {
        Member currentUser = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);

        Member member;
        try {
            member = organizationMemberService.addMember(organization, input.toMember(), input.roleOrDefault(),
                    currentUser);
        } catch (ConstraintViolationException e) {
            String message = e.getConstraintViolations()
                    .stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .collect(Collectors.joining(", "));
            LOG.warn("Validation failed for new member: {}", message);
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST).entity(message).build());
        }

        return Response.status(Response.Status.CREATED)
                .entity(OrganizationMemberResponse.of(member, organization))
                .build();
    }

    @PUT
    @Path("/my/members/{memberId}/role")
    @PermissionsAllowed(Permission.Names.MANAGE_ROLES)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "changeOrganizationMemberRole", summary = "Change a member's role", description = "Gives a member of the current user's organization another role: OWNER, ADMIN (board), TREASURER or VIEWER. Needs the MANAGE_ROLES permission, and MANAGE_OWNERS to make someone an owner or to change an owner, so there is always at least one owner. Nobody can change their own role. The new role applies with the member's next request.")
    @APIResponse(responseCode = "200", description = "Role changed; the member with the new role", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OrganizationMemberResponse.class)))
    @APIResponse(responseCode = "400", description = "No role, or a role that cannot be given, was given (also the owner role in an organization of an association, whose managers act as its owners)")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "The current user may not manage roles, or not owners when an owner is involved")
    @APIResponse(responseCode = "404", description = "No member with that id in the current user's organization")
    @APIResponse(responseCode = "409", description = "The member is the current user, or the last owner of an organization without an association, who stays an owner (code LAST_OWNER), or the role comes from a group at the identity provider (code ROLE_FROM_IDENTITY_PROVIDER)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public OrganizationMemberResponse changeMemberRole(@Context SecurityContext securityContext,
            @PathParam("memberId") @Parameter(description = "Id of the member whose role changes") long memberId,
            @Parameter(description = "The new role") MemberRoleInput input) {
        Member currentUser = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);
        Member member = organizationMemberService.changeRole(organization, memberId,
                input == null ? null : input.role(), currentUser);
        return OrganizationMemberResponse.of(member, organization);
    }

    @PUT
    @Path("/my/members/{memberId}")
    @PermissionsAllowed(Permission.Names.MANAGE_MEMBERS)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "updateOrganizationMember", summary = "Correct a member's details", description = "Corrects the first name, last name and, while the membership in the current user's organization is pending (INVITED or INVITATION_FAILED), the email address of a member. While pending, a name corrects the name the invitation went out under, and the person's own name only if they exist for this invitation alone (only membership, account made by the invitation, never logged in). A corrected address never takes the person's account along, and the answer does not tell whether the new address belongs to an account: the new address is always invited like any other and returned with a new id, and the person is taken out of the organization (and deleted with their unused account if they existed for the invitation alone). Once the membership is active, a corrected name changes the person's own name, and only on an installation with a single organization; with several, the person changes it in their profile (409, code NAME_MANAGED_BY_PERSON; names sent unchanged are no correction). A set-password link (setupLink) is returned only on an installation with a single organization. Fields left out keep their value. Needs the MANAGE_MEMBERS permission, and MANAGE_OWNERS to correct the address of an owner's invitation.")
    @APIResponse(responseCode = "200", description = "Member corrected, or the invitation of the corrected address", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OrganizationMemberResponse.class)))
    @APIResponse(responseCode = "400", description = "A name is blank or the email is invalid")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "The current user may not manage members, or not owners when an owner's invitation gets a new address")
    @APIResponse(responseCode = "404", description = "No member with that id in the current user's organization")
    @APIResponse(responseCode = "409", description = "The email belongs to a member of the organization (code ALREADY_MEMBER), or the member works in the organization already and keeps their email, or their name would change while the installation has several organizations, as only the person changes it then (code NAME_MANAGED_BY_PERSON), or the invitation changed while it was corrected (code INVITATION_CHANGED)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response updateMember(@Context SecurityContext securityContext,
            @PathParam("memberId") @Parameter(description = "Id of the member to correct") long memberId,
            @Parameter(description = "The corrected details") MemberUpdateInput input) {
        Member currentUser = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);
        try {
            Member member = organizationMemberService.updateMember(organization, memberId,
                    input == null ? new MemberUpdateInput(null, null, null) : input, currentUser);
            return Response.ok(OrganizationMemberResponse.of(member, organization)).build();
        } catch (ConstraintViolationException e) {
            String message = e.getConstraintViolations()
                    .stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .collect(Collectors.joining(", "));
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST).entity(message).build());
        }
    }

    @GET
    @Path("/my/permissions")
    @Authenticated
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyPermissions", summary = "Get my permissions in my organization", description = "Returns what the current user may do in the organization this request acts in (path prefix /v/{slug}, otherwise the last selected one), derived from the role they hold in it.")
    @APIResponse(responseCode = "200", description = "The current user's permissions", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = SchemaType.ARRAY, implementation = Permission.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "User has no organization")
    public Set<Permission> getMyPermissions(@Context SecurityContext securityContext) {
        Member currentUser = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);
        return accessService.permissions(currentUser, organization);
    }

    @DELETE
    @Path("/my/members/{memberId}")
    @PermissionsAllowed(Permission.Names.MANAGE_MEMBERS)
    @Operation(operationId = "removeOrganizationMember", summary = "Remove a member from my organization", description = "Removes a person from the current user's organization. Needs the MANAGE_MEMBERS permission, and MANAGE_OWNERS to remove an owner; nobody can remove themselves. Only hopps's own records are deleted: the person's account at the identity provider (Keycloak or Authentik) stays untouched, so they can still log in there, just no longer into this organization.")
    @APIResponse(responseCode = "204", description = "Member removed")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "403", description = "The current user may not manage members, or not owners when the member is one")
    @APIResponse(responseCode = "404", description = "No member with that id in the current user's organization")
    @APIResponse(responseCode = "409", description = "The member to remove is the current user, or the last owner of an organization without an association (code LAST_OWNER), or the role comes from a group at the identity provider (code ROLE_FROM_IDENTITY_PROVIDER)", content = @Content(mediaType = MediaType.APPLICATION_JSON))
    public Response removeMemberFromMyOrganization(@Context SecurityContext securityContext,
            @PathParam("memberId") @Parameter(description = "Id of the member to remove") long memberId) {
        Member currentUser = securityUtils.getCurrentUser(securityContext);
        Organization organization = securityUtils.getUserOrganization(securityContext);
        organizationMemberService.removeMember(organization, memberId, currentUser);
        return Response.noContent().build();
    }

    @POST
    @Path(("validate"))
    @Authenticated
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Validates the organization input")
    @APIResponse(responseCode = "200", description = "Validation successful", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    @APIResponse(responseCode = "400", description = "Validation failed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValidationResult.class)))
    public ValidationResult validate(Organization organization) {

        ValidationResult result = RestValidator.forCandidate(organization)
                .with(validator)
                .build();

        LOG.info("Validating organization {}", organization.getSlug());

        if (result.isValid() == ValidationResult.Validity.INVALID) {
            Response response = Response.status(Response.Status.BAD_REQUEST).entity(result).build();
            throw new BadRequestException(response);
        }

        return result;
    }

    /**
     * Organizations can only be registered in a euro or Swiss franc country (see {@link Currency}). A missing country
     * is accepted for older clients; the organization then keeps the default currency.
     */
    private static void requireSupportedCountry(String country) {
        if (country != null && !Currency.isSupportedCountry(country)) {
            throw new BadRequestException("Organizations can only be registered in a euro or Swiss franc country");
        }
    }
}
