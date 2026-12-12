package app.hopps.verband.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.domain.SupportAccessAudit;
import app.hopps.member.service.PlatformAdminMembers;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.verband.api.dto.AdminVerbandDetail;
import app.hopps.verband.api.dto.AdminVerbandInput;
import app.hopps.verband.api.dto.AdminVerbandMember;
import app.hopps.verband.api.dto.AdminVerbandOrganization;
import app.hopps.verband.api.dto.AdminVerbandRow;
import app.hopps.verband.api.dto.AdminVerbandUpdateInput;
import app.hopps.verband.api.dto.NewManagerInput;
import app.hopps.verband.api.dto.VerbandManagerResponse;
import app.hopps.verband.api.dto.VerbandRef;
import app.hopps.verband.api.dto.VerbandSupportAccessTicket;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.repository.VerbandRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import org.eclipse.microprofile.jwt.Claims;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the platform admin (the hopps team) does with associations: create and move them, appoint their first managers,
 * and attach existing organizations to them or detach them again. Only on installations with several organizations.
 * <p>
 * An organization that joins an association has no owners of its own any more, as the association's managers act as its
 * owners: its owners become admins. One that leaves needs an owner again, chosen from its members. Both happen under
 * the organization's row lock ({@link OrganizationRepository#lockForOwnerChange}), the lock every change to who owns it
 * takes, so no owner can be made at the same moment from a request that read the organization before.
 */
@ApplicationScoped
public class VerbandAdminService {

    private static final Logger LOG = LoggerFactory.getLogger(VerbandAdminService.class);

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    VerbandService verbandService;

    @Inject
    VerbandManagerService verbandManagerService;

    @Inject
    VerbandAccess verbandAccess;

    @Inject
    Validator validator;

    @Inject
    EntityManager entityManager;

    @Inject
    VerbandPresetService verbandPresetService;

    @Inject
    PlatformAdminMembers platformAdminMembers;

    /** Every association, sorted by name, with how many organizations and managers it has itself. */
    @Transactional
    public List<AdminVerbandRow> list() {
        List<Verband> verbaende = verbandRepository
                .find("select v from Verband v left join fetch v.parent where v.deletedAt is null")
                .list();
        Map<Long, Long> organizations = countBy(
                "select o.verband.id, count(o) from Organization o where o.verband is not null group by o.verband.id");
        Map<Long, Long> managers = countBy(
                "select vm.verband.id, count(vm) from VerbandManager vm group by vm.verband.id");
        return verbaende.stream()
                .sorted(Comparator.comparing(Verband::getName, VerbandService.collator()))
                .map(verband -> {
                    Verband parent = VerbandService.activeParent(verband);
                    return new AdminVerbandRow(verband.getSlug(), verband.getName(),
                            parent == null ? null : parent.getSlug(),
                            organizations.getOrDefault(verband.getId(), 0L),
                            managers.getOrDefault(verband.getId(), 0L),
                            verband.getCreatedAt());
                })
                .toList();
    }

    /**
     * Creates an association, below another one or at the top.
     *
     * @throws BadRequestException
     *             if there is no active association with the parent's slug
     * @throws ConstraintViolationException
     *             if the name or slug is missing or invalid, or the slug is reserved
     * @throws app.hopps.shared.validation.NonUniqueConstraintViolation.NonUniqueConstraintViolationException
     *             if the slug is taken, also by a deleted association
     */
    @Transactional
    public AdminVerbandDetail create(AdminVerbandInput input) {
        Verband parent = parentOf(input.parentSlug());
        Verband created = verbandService.persistNew(input.name(), input.slug(), parent);
        LOG.info("The platform admin created association {}{}", created.getSlug(),
                parent == null ? "" : " below " + parent.getSlug());
        return detailOf(created);
    }

    /**
     * The association with its place in the tree, its managers and its organizations.
     *
     * @throws NotFoundException
     *             if there is no active association with the slug
     */
    @Transactional
    public AdminVerbandDetail detail(String slug) {
        return detailOf(require(slug));
    }

    /**
     * Renames an association and moves it below another one or to the top. Its slug, managers and organizations stay;
     * whoever manages the associations above its new place manages it from now on, and those above its old place no
     * longer do; the organizations below take over the category presets of the associations above its new place and
     * keep those of its old place as their own groups; what it and those below it added to presets of its old place is
     * withdrawn there. Moves happen one after the other ({@link VerbandRepository#lockHierarchy()}), so two of them
     * cannot together put two associations below each other.
     *
     * @throws NotFoundException
     *             if there is no active association with the slug
     * @throws BadRequestException
     *             if the new parent does not exist, or is the association itself or one below it
     * @throws ConstraintViolationException
     *             if the name is missing or too long
     * @throws PresetConflictException
     *             if a category preset of the association or one below it has the name of one of its new place
     */
    @Transactional
    public AdminVerbandDetail update(String slug, AdminVerbandUpdateInput input) {
        verbandRepository.lockHierarchy();
        Verband verband = require(slug);
        Verband parent = parentOf(input.parentSlug());
        if (parent != null && verbandRepository.isSelfOrBelow(parent.getId(), verband.getId())) {
            throw new BadRequestException("An association cannot be moved below itself or one of its sub-associations");
        }
        // one lock set in id order: no category preset change of the old or new place interleaves with the move
        verbandRepository.lockAll(verbandPresetService.locksForMove(verband, parent));
        verbandPresetService.checkMove(verband, parent);
        List<Long> oldPath = VerbandPresetService.path(verband);
        verband.setName(input.name() == null ? null : input.name().trim());
        verband.setParent(parent);
        Set<ConstraintViolation<Verband>> violations = validator.validate(verband);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        verbandAccess.forgetAll();
        verbandPresetService.moved(verband, oldPath);
        LOG.info("The platform admin moved association {} {}", slug,
                parent == null ? "to the top" : "below " + parent.getSlug());
        return detailOf(verband);
    }

    /**
     * Appoints a manager of the association, as a manager would ({@link VerbandManagerService#appoint}). Not in one
     * transaction: the identity provider call and the notice stay outside of the transactions that write.
     *
     * @throws NotFoundException
     *             if there is no active association with the slug
     */
    public VerbandManagerResponse appointManager(String slug, NewManagerInput input) {
        return verbandManagerService.appointAsPlatformAdmin(require(slug), input);
    }

    /**
     * Ends a manager's appointment, also the last one's.
     *
     * @throws NotFoundException
     *             if there is no active association with the slug, or the person is not appointed for it
     */
    public void removeManager(String slug, long memberId) {
        verbandManagerService.removeAsPlatformAdmin(require(slug), memberId);
    }

    /**
     * Attaches an existing organization to the association. Its owners become admins, as the association's managers act
     * as its owners from now on. It takes over the category presets of the association and those above it; an own group
     * of the same name as a preset gets "(alt)" added to its name. Attaching it where it belongs already changes
     * nothing.
     *
     * @throws NotFoundException
     *             if there is no active association with the slug, or no organization with the id
     * @throws AlreadyInVerbandException
     *             if the organization belongs to another association
     */
    @Transactional
    public void attach(String slug, long organizationId) {
        verbandRepository.lockHierarchyShared();
        Verband verband = require(slug);
        // association rows before the organization's (lock order: see VerbandPresetService)
        verbandPresetService.lockFor(verband);
        Organization organization = lockOrganization(organizationId);
        if (organization.getVerband() != null) {
            if (organization.getVerband().getId().equals(verband.getId())) {
                return;
            }
            throw new AlreadyInVerbandException();
        }
        organization.setVerband(verband);
        int demoted = entityManager
                .createQuery("update MemberOrganization mo set mo.role = :admin"
                        + " where mo.organization.id = :organizationId and mo.role = :owner")
                .setParameter("admin", Role.ADMIN)
                .setParameter("owner", Role.OWNER)
                .setParameter("organizationId", organizationId)
                .executeUpdate();
        verbandAccess.forgetAll();
        verbandPresetService.reconcile(organization);
        LOG.info("The platform admin attached organization {} to association {}; {} owner(s) became admins",
                organization.getSlug(), verband.getSlug(), demoted);
    }

    /**
     * Detaches an organization from the association. As it has no association's managers any more, one of its active
     * members becomes its owner. The category presets of the associations become its own groups with own values.
     *
     * @param newOwnerMemberId
     *            the member who becomes the organization's owner
     *
     * @throws NotFoundException
     *             if there is no active association with the slug, or the organization does not belong to it
     * @throws BadRequestException
     *             if no new owner is given, or the person is no member of the organization
     * @throws OwnerNotActiveException
     *             if the person has not started to work in the organization yet: their membership is not active
     */
    @Transactional
    public void detach(String slug, long organizationId, Long newOwnerMemberId) {
        verbandRepository.lockHierarchyShared();
        Verband verband = require(slug);
        if (newOwnerMemberId == null) {
            throw new BadRequestException("A member who becomes the organization's owner is required");
        }
        // the associations it leaves, before the organization's row (lock order: see VerbandPresetService): no sync of
        // their presets may add to it while it lets them go
        verbandPresetService.lockFor(verband);
        Organization organization = lockOrganization(organizationId);
        if (organization.getVerband() == null || !organization.getVerband().getId().equals(verband.getId())) {
            throw new NotFoundException("Organization " + organizationId + " does not belong to " + slug);
        }
        MemberOrganization membership = MemberOrganization
                .<MemberOrganization> find("member.id = ?1 and organization.id = ?2", newOwnerMemberId,
                        organizationId)
                .firstResult();
        if (membership == null) {
            throw new BadRequestException("Member " + newOwnerMemberId + " is no member of the organization");
        }
        // Read under the organization's lock; a pending invitee could not act as the only owner.
        if (membership.getStatus() != MemberStatus.ACTIVE) {
            throw new OwnerNotActiveException();
        }
        organization.setVerband(null);
        membership.setRole(Role.OWNER);
        verbandAccess.forgetAll();
        verbandPresetService.reconcile(organization);
        LOG.info("The platform admin detached organization {} from association {}; member {} became its owner",
                organization.getSlug(), slug, newOwnerMemberId);
    }

    /**
     * Loads the organization with its row locked, before it is read anywhere else in the transaction, so it is read as
     * stored under the lock that every change to who owns it takes. Only the hierarchy and association locks come
     * before it (lock order: see VerbandPresetService).
     */
    private Organization lockOrganization(long organizationId) {
        Organization organization = organizationRepository.findById(organizationId, LockModeType.PESSIMISTIC_WRITE);
        if (organization == null || organization.getDeletedAt() != null) {
            throw new NotFoundException("No organization " + organizationId);
        }
        return organization;
    }

    private AdminVerbandDetail detailOf(Verband verband) {
        Verband parent = VerbandService.activeParent(verband);
        List<VerbandRef> subAssociations = verbandRepository
                .list("parent.id = ?1 and deletedAt is null", verband.getId())
                .stream()
                .sorted(Comparator.comparing(Verband::getName, VerbandService.collator()))
                .map(VerbandRef::of)
                .toList();
        List<Organization> belonging = organizationRepository.list("verband.id", verband.getId());
        Map<Long, List<AdminVerbandMember>> candidates = ownerCandidates(
                belonging.stream().map(Organization::getId).toList());
        List<AdminVerbandOrganization> organizations = belonging.stream()
                .sorted(Comparator.comparing(Organization::getName, VerbandService.collator()))
                .map(organization -> new AdminVerbandOrganization(organization.getId(), organization.getSlug(),
                        organization.getName(), candidates.getOrDefault(organization.getId(), List.of())))
                .toList();
        return new AdminVerbandDetail(verband.getSlug(), verband.getName(),
                parent == null ? null : VerbandRef.of(parent), subAssociations,
                verbandManagerService.listOf(verband), organizations, verband.getCreatedAt());
    }

    /**
     * The active members of each organization, sorted by name: who can become its owner when it leaves the association
     * ({@link #detach}).
     */
    private Map<Long, List<AdminVerbandMember>> ownerCandidates(List<Long> organizationIds) {
        if (organizationIds.isEmpty()) {
            return Map.of();
        }
        Comparator<AdminVerbandMember> byName = Comparator
                .comparing((AdminVerbandMember m) -> m.lastName() == null ? "" : m.lastName(),
                        VerbandService.collator())
                .thenComparing(m -> m.firstName() == null ? "" : m.firstName(), VerbandService.collator());
        Map<Long, List<AdminVerbandMember>> candidates = new HashMap<>();
        MemberOrganization
                .<MemberOrganization> find("select mo from MemberOrganization mo join fetch mo.member"
                        + " where mo.organization.id in ?1 and mo.status = ?2", organizationIds, MemberStatus.ACTIVE)
                .list()
                .forEach(membership -> candidates
                        .computeIfAbsent(membership.getOrganization().getId(), id -> new ArrayList<>())
                        .add(new AdminVerbandMember(membership.getMember().id, membership.getMember().getFirstName(),
                                membership.getMember().getLastName(), membership.getMember().getEmail())));
        candidates.values().forEach(list -> list.sort(byName));
        return candidates;
    }

    /** The parent named by its slug, or null for none. */
    private Verband parentOf(String parentSlug) {
        if (parentSlug == null || parentSlug.isBlank()) {
            return null;
        }
        Verband parent = verbandRepository.findActiveBySlug(parentSlug.trim());
        if (parent == null) {
            throw new BadRequestException("No association " + parentSlug + " to place it below");
        }
        return parent;
    }

    /**
     * Records that the platform admin behind the token opens the association, to manage it in the member app through
     * support access, and makes sure hopps knows them as a person (without any membership or appointment), like opening
     * an organization does.
     *
     * @throws NotFoundException
     *             if there is no active association with the slug
     * @throws jakarta.ws.rs.ClientErrorException
     *             (409) if the admin cannot become a person in hopps, see {@link PlatformAdminMembers#ensure}
     */
    @Transactional
    public VerbandSupportAccessTicket openForSupport(String slug, JsonWebToken jwt) {
        Verband verband = require(slug);
        Member admin = platformAdminMembers.ensure(jwt);
        SupportAccessAudit.of(jwt.getSubject(), jwt.getClaim(Claims.email), verband, Instant.now()).persist();
        LOG.info("Admin {} (member {}) opens association {} for support access", jwt.getSubject(), admin.id,
                verband.getSlug());
        return new VerbandSupportAccessTicket(verband.getSlug(), verband.getName());
    }

    private Verband require(String slug) {
        Verband verband = verbandRepository.findActiveBySlug(slug);
        if (verband == null) {
            throw new NotFoundException("No association " + slug);
        }
        return verband;
    }

    private Map<Long, Long> countBy(String query) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : entityManager.createQuery(query, Object[].class).getResultList()) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }
}
