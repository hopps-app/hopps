package app.hopps.verband.service;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Currency;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.model.OrganizationInput;
import app.hopps.organization.repository.AdminOrganizationRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.CreationValidationDelegate;
import app.hopps.shared.security.PlatformAdminAccess;
import app.hopps.shared.validation.NonUniqueConstraintViolation;
import app.hopps.verband.api.dto.MyVerbandResponse;
import app.hopps.verband.api.dto.NewVerbandInput;
import app.hopps.verband.api.dto.VerbandAccessResponse;
import app.hopps.verband.api.dto.VerbandManagerResponse;
import app.hopps.verband.api.dto.VerbandOverviewResponse;
import app.hopps.verband.api.dto.VerbandRef;
import app.hopps.verband.api.dto.VerbandVereinResponse;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.Collator;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What association managers see and do in their associations: the overview, organizations and sub-associations they
 * create. An association is visible only to the people who manage it, directly or through an association above it, and
 * to the platform admin behind the request (support access, {@link PlatformAdminAccess}); to everyone else it looks
 * like one that does not exist (404).
 */
@ApplicationScoped
public class VerbandService {

    private static final Logger LOG = LoggerFactory.getLogger(VerbandService.class);

    /** The roles whose holders are listed as an organization's admins in the overview. */
    private static final Set<Role> ADMIN_ROLES = Set.of(Role.ADMIN, Role.OWNER);

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    AdminOrganizationRepository adminOrganizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    CreationValidationDelegate creationValidationDelegate;

    @Inject
    VerbandAccess verbandAccess;

    @Inject
    Validator validator;

    @Inject
    VerbandPresetService verbandPresetService;

    @Inject
    PlatformAdminAccess platformAdminAccess;

    /**
     * The association with the slug, if the member manages it, directly or through an association above it, or is the
     * platform admin behind the current request (support access).
     *
     * @throws NotFoundException
     *             if the association does not exist, is deleted, or the member does not manage it: all look the same
     */
    public Verband requireManaged(Member member, String slug) {
        Verband verband = verbandRepository.findActiveBySlug(slug);
        if (verband == null || !mayManage(member, verband)) {
            throw new NotFoundException("No association " + slug);
        }
        return verband;
    }

    /**
     * Whether the member acts in the association through support access: they are the platform admin behind the current
     * request and do not manage it themselves (directly or through an association above it). The one answer behind the
     * support banner of the association overview.
     */
    public boolean actsAsPlatformAdmin(Member member, Verband verband) {
        return verband != null && platformAdminAccess.isPlatformAdmin(member)
                && !verbandAccess.managesVerband(member, verband);
    }

    /**
     * Whether the member may manage the association: as one of its managers, directly or through an association above
     * it, or as the platform admin behind the current request. Like {@link #mine}, the list of a platform admin's
     * associations does not grow by this: support access is decided for one association at a time.
     */
    private boolean mayManage(Member member, Verband verband) {
        return verband != null
                && (verbandAccess.managesVerband(member, verband) || platformAdminAccess.isPlatformAdmin(member));
    }

    /** Every association the member manages, directly or through one above it, sorted by name. */
    public List<MyVerbandResponse> mine(Member member) {
        Set<Long> ids = verbandAccess.managedVerbandIds(member);
        if (ids.isEmpty()) {
            return List.of();
        }
        return verbandRepository.find("select v from Verband v left join fetch v.parent where v.id in ?1", ids)
                .list()
                .stream()
                .sorted(Comparator.comparing(Verband::getName, collator()))
                .map(verband -> new MyVerbandResponse(verband.getSlug(), verband.getName(),
                        visibleParent(member, verband) == null ? null : verband.getParent().getSlug()))
                .toList();
    }

    /**
     * The overview of an association. Opening it takes up the member's pending appointments for it and those above it
     * ({@link VerbandAccess#recordActivity}).
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or it does not exist
     */
    public VerbandOverviewResponse overview(Member member, String slug) {
        Verband verband = requireManaged(member, slug);
        verbandAccess.recordActivity(member, verband.getId());

        Verband parent = visibleParent(member, verband);
        List<VerbandRef> subAssociations = verbandRepository
                .list("parent.id = ?1 and deletedAt is null", verband.getId())
                .stream()
                .sorted(Comparator.comparing(Verband::getName, collator()))
                .map(VerbandRef::of)
                .toList();

        List<Organization> organizations = organizationRepository.list("verband.id", verband.getId())
                .stream()
                .sorted(Comparator.comparing(Organization::getName, collator()))
                .toList();
        List<Long> organizationIds = organizations.stream().map(Organization::getId).toList();
        Map<Long, List<String>> admins = adminNames(organizationIds);
        Map<Long, Instant> lastActivity = adminOrganizationRepository.lastActivityByOrganization(organizationIds);
        List<VerbandVereinResponse> vereine = organizations.stream()
                .map(organization -> new VerbandVereinResponse(organization.getSlug(), organization.getName(),
                        admins.getOrDefault(organization.getId(), List.of()),
                        lastActivity.get(organization.getId())))
                .toList();

        return new VerbandOverviewResponse(verband.getSlug(), verband.getName(),
                parent == null ? null : VerbandRef.of(parent), subAssociations, vereine, true,
                actsAsPlatformAdmin(member, verband));
    }

    /**
     * Creates an organization that belongs to the association, with its root bommel like a registered one, but without
     * any member: the managers reach it through the association and invite its first admins. It gets the category
     * presets of the association and of all associations above it.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or it does not exist
     * @throws BadRequestException
     *             if the country is not one hopps keeps books for
     * @throws ConstraintViolationException
     *             if a field is missing or invalid
     * @throws NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if the slug is taken
     */
    @Transactional
    public VerbandVereinResponse createOrganization(Member member, String slug, OrganizationInput input) {
        verbandRepository.lockHierarchyShared();
        Verband verband = requireManaged(member, slug);
        // before the organization is inserted, which locks the association for key share (see VerbandPresetService)
        verbandPresetService.lockFor(verband);
        if (input.country() != null && !Currency.isSupportedCountry(input.country())) {
            throw new BadRequestException("Organizations can only be registered in a euro or Swiss franc country");
        }
        Organization organization = input.toOrganization();
        organization.setVerband(verband);
        Set<ConstraintViolation<Organization>> violations = validator.validate(organization);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        creationValidationDelegate.validateSlugUnique(organization);

        Bommel rootBommel = new Bommel();
        rootBommel.setName(organization.getName());
        rootBommel.setParent(null);
        rootBommel.setOrganization(organization);
        rootBommel.setEmoji(Bommel.DEFAULT_ROOT_BOMMEL_EMOJI);
        organization.setRootBommel(rootBommel);
        organizationRepository.persist(organization);
        bommelRepository.persist(rootBommel);
        verbandPresetService.reconcile(organization);

        LOG.info("Member {} created organization {} in association {}", member.id, organization.getSlug(),
                verband.getSlug());
        return new VerbandVereinResponse(organization.getSlug(), organization.getName(), List.of(), null);
    }

    /**
     * Creates a sub-association below the association. Nobody is appointed for it: the managers of the association
     * manage it, and may appoint its own managers.
     *
     * @throws NotFoundException
     *             if the member does not manage the association, or it does not exist
     * @throws ConstraintViolationException
     *             if the name or slug is missing or invalid
     * @throws NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if the slug is taken, also by a deleted association
     */
    @Transactional
    public VerbandRef createSubAssociation(Member member, String slug, NewVerbandInput input) {
        Verband parent = requireManaged(member, slug);
        Verband child = persistNew(input.name(), input.slug(), parent);

        LOG.info("Member {} created sub-association {} below {}", member.id, child.getSlug(), parent.getSlug());
        return VerbandRef.of(child);
    }

    /**
     * Creates an association, below the given one or at the top. Nobody is appointed for it; whoever manages the parent
     * manages it too.
     *
     * @throws ConstraintViolationException
     *             if the name or slug is missing or invalid, or the slug is reserved
     * @throws NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if the slug is taken, also by a deleted association
     */
    @Transactional
    public Verband persistNew(String name, String slug, Verband parent) {
        Verband verband = new Verband(trim(name), trim(slug), parent);
        Set<ConstraintViolation<Verband>> violations = validator.validate(verband);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        if (verbandRepository.findBySlug(verband.getSlug()) != null) {
            throw new NonUniqueConstraintViolation.NonUniqueConstraintViolationException(
                    Set.of(new NonUniqueConstraintViolation("slug", verband)));
        }
        verbandRepository.persist(verband);
        // Everyone who manages the parent manages the new one too.
        verbandAccess.forgetAll();
        return verband;
    }

    /**
     * Who reaches the organization through its association, for its members to see: the association and the names of
     * the people appointed for it and for the associations above it (up to the first deleted one). Nothing for an
     * organization without an association, or whose association is deleted.
     */
    public VerbandAccessResponse accessTo(Organization organization) {
        Verband verband = organization.getVerband();
        if (verband == null || verband.getDeletedAt() != null) {
            return VerbandAccessResponse.NONE;
        }
        Set<Long> chain = verbandRepository.chainUp(verband.getId());
        // A person appointed at several levels is named once, from the appointment that shows them best: an active one
        // (their own name) before a pending one (the name it went out under), the oldest of equals.
        Map<Long, VerbandManager> byPerson = new LinkedHashMap<>();
        for (VerbandManager appointment : verbandManagerRepository.listWithMembers(chain)) {
            byPerson.merge(appointment.getMember().id, appointment, VerbandService::shownBetter);
        }
        return new VerbandAccessResponse(VerbandRef.of(verband), byPerson.values()
                .stream()
                .map(appointment -> VerbandManagerResponse.of(appointment).displayName())
                .sorted(collator())
                .toList());
    }

    /** Of two appointments of one person, the active one, else the older one. */
    private static VerbandManager shownBetter(VerbandManager one, VerbandManager other) {
        boolean oneActive = one.getStatus() == MemberStatus.ACTIVE;
        if (oneActive != (other.getStatus() == MemberStatus.ACTIVE)) {
            return oneActive ? one : other;
        }
        return one.id <= other.id ? one : other;
    }

    /**
     * The names of the admins of each organization, sorted; while a membership is pending, the name the invitation went
     * out under, as in the member list.
     */
    private Map<Long, List<String>> adminNames(Collection<Long> organizationIds) {
        if (organizationIds.isEmpty()) {
            return Map.of();
        }
        List<MemberOrganization> memberships = MemberOrganization
                .<MemberOrganization> find("select mo from MemberOrganization mo join fetch mo.member"
                        + " where mo.organization.id in ?1 and mo.role in ?2", organizationIds, ADMIN_ROLES)
                .list();
        return memberships.stream()
                .collect(Collectors.groupingBy(membership -> membership.getOrganization().getId(),
                        Collectors.mapping(VerbandService::displayName,
                                Collectors.collectingAndThen(Collectors.toList(),
                                        list -> list.stream().sorted(collator()).toList()))));
    }

    private static String displayName(MemberOrganization membership) {
        Member member = membership.getMember();
        boolean pending = membership.getStatus() != MemberStatus.ACTIVE;
        String first = pending ? membership.getInvitedFirstName() : member.getFirstName();
        String last = pending ? membership.getInvitedLastName() : member.getLastName();
        return ((first == null ? "" : first.strip()) + " " + (last == null ? "" : last.strip())).strip();
    }

    /** The association above, unless there is none or it is deleted. */
    /**
     * The parent, only if it is not deleted and the member may manage it too; a manager of a sub-association gets no
     * link up, the platform admin always does.
     */
    private Verband visibleParent(Member member, Verband verband) {
        Verband parent = activeParent(verband);
        return mayManage(member, parent) ? parent : null;
    }

    static Verband activeParent(Verband verband) {
        Verband parent = verband.getParent();
        return parent == null || parent.getDeletedAt() != null ? null : parent;
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    static Collator collator() {
        return Collator.getInstance(Locale.GERMAN);
    }
}
