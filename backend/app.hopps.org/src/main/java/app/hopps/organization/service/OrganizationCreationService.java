package app.hopps.organization.service;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.domain.EmailAddress;
import app.hopps.shared.tenancy.TenancyService;
import app.hopps.shared.validation.NonUniqueConstraintViolation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service for creating new organizations with their owners. This service replaces the former BPMN-based workflow and
 * orchestrates all steps required for organization creation in plain Java.
 * <p>
 * The creation process follows these steps:
 * </p>
 * <ol>
 * <li>Validate constraints on Organization and Member entities</li>
 * <li>Validate uniqueness of email (owner) and slug (organization)</li>
 * <li>Create user with the identity provider</li>
 * <li>Persist Organization, Member, and root Bommel entities</li>
 * </ol>
 */
@ApplicationScoped
public class OrganizationCreationService {

    private static final Logger LOG = LoggerFactory.getLogger(OrganizationCreationService.class);

    @Inject
    CreationValidationDelegate validationDelegate;

    @Inject
    IdentityProvisioningService identityProvisioningService;

    @Inject
    PersistOrganizationDelegate persistenceDelegate;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    TenancyService tenancyService;

    /**
     * Creates a new organization with its owner.
     * <p>
     * On a single-tenant installation this is the initial setup and only allowed once; afterwards it fails with 403
     * ({@code SETUP_COMPLETE}). The check runs here, before the Keycloak user is provisioned, and again under a lock
     * inside the persisting transaction, so two concurrent setup requests cannot both get through.
     * </p>
     *
     * @param organization
     *            The organization to create
     * @param owner
     *            The owner/initial member of the organization
     * @param newPassword
     *            The password for the new identity provider account
     *
     * @throws ConstraintViolationException
     *             if validation of organization or owner fails
     * @throws NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if email or slug already exists
     * @throws jakarta.ws.rs.WebApplicationException
     *             if the identity provider account cannot be created
     * @throws jakarta.ws.rs.ForbiddenException
     *             if the single-tenant installation already has its organization, or its setup is reserved for the
     *             configured owner account
     */
    public void createOrganization(Organization organization, Member owner, String newPassword) {
        LOG.info("Starting organization creation: slug={}", organization.getSlug());

        // Step 0: On a single-tenant installation, sign-up is only the one-time initial setup
        tenancyService.assertAnonymousSignUpAllowed();

        // Step 1: Validate constraints using Jakarta Bean Validation
        LOG.debug("Validating constraints for organization and owner");
        validationDelegate.validateWithValidator(organization, owner);

        // Step 2: Validate uniqueness of email and slug
        LOG.debug("Validating uniqueness of email and slug");
        validationDelegate.validateUniqueness(organization, owner);

        // Step 3: Create user with the identity provider
        // TODO: send duplicate responso if the email is already in the identity provider
        LOG.debug("Creating identity provider account for the owner");
        identityProvisioningService.createOwner(owner, newPassword);
        owner.setAccountCreatedByHopps(true);
        LOG.info("Successfully created identity provider account: {}", owner.getKeycloakId());

        // Step 4: Persist JPA entities (Organization, Member, root Bommel)
        LOG.debug("Persisting organization entities");
        persistenceDelegate.persistOrg(organization, owner);
        LOG.info("Successfully created organization: {}", organization.getSlug());
    }

    /**
     * Creates an organization for an already-authenticated Keycloak user. The user's member is looked up by their
     * Keycloak id (JWT {@code sub}) and created on the fly if it doesn't exist yet — no new Keycloak user is
     * provisioned. The organization is linked to that member (with a root bommel) and becomes the one they last
     * selected, also if they already belong to other organizations.
     *
     * @throws ConstraintViolationException
     *             if the organization (or the newly built member) fails bean validation
     * @throws NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if the slug already exists
     * @throws jakarta.ws.rs.ForbiddenException
     *             (403, {@code SETUP_COMPLETE}) on a single-tenant installation that already has its organization.
     *             Until then this is the initial setup for an account the identity provider already knows; afterwards
     *             access is granted by invitation only. 403 {@code SETUP_NOT_ALLOWED} when the setup is reserved for an
     *             owner account with a different email
     */
    @Transactional
    public Organization createOrganizationForCurrentUser(Organization organization, String keycloakId, String email,
            String firstName, String lastName) {
        tenancyService.assertSignUpAllowedFor(email);

        if (keycloakId == null || keycloakId.isBlank()) {
            throw new ClientErrorException("Missing user identity", Response.Status.UNAUTHORIZED);
        }

        Member member = memberRepository.findByKeycloakId(keycloakId);
        boolean newMember = member == null;
        if (newMember) {
            member = new Member();
            member.setKeycloakId(keycloakId);
            // Lowercase like invitations and the identity providers store it.
            member.setEmail(EmailAddress.normalize(email));
            member.setFirstName(firstName);
            member.setLastName(lastName);
            // The Keycloak account already exists — this member is only catching up with an identity that can log in.
            member.setStatus(MemberStatus.ACTIVE);
        }

        // Validate the organization (and the member's mandatory fields); the email uniqueness check is skipped because
        // the account already exists — only the slug must be unique.
        validationDelegate.validateWithValidator(organization, member);
        validationDelegate.validateSlugUnique(organization);

        Bommel rootBommel = new Bommel();
        rootBommel.setName(organization.getName());
        rootBommel.setParent(null);
        rootBommel.setOrganization(organization);
        rootBommel.setEmoji(Bommel.DEFAULT_ROOT_BOMMEL_EMOJI);
        rootBommel.setResponsibleMember(member);

        organization.setRootBommel(rootBommel);

        // Link the membership only once both ends exist - see PersistOrganizationDelegate#persistOrg for why the
        // references form a cycle that persisting first and linking afterwards untangles.
        if (newMember) {
            memberRepository.persist(member);
        }
        organizationRepository.persist(organization);
        bommelRepository.persist(rootBommel);

        member.addOrganization(organization, Role.OWNER);
        organization.addMember(member, Role.OWNER);
        member.setLastOrganization(organization);

        LOG.info("Created organization {} for existing user {}", organization.getSlug(), keycloakId);
        return organization;
    }
}
