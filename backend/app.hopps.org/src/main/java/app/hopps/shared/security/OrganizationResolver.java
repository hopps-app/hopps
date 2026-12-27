package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.verband.service.VerbandAccess;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The one place that decides which organization a request acts in, and which organizations a member may act in at all.
 * {@link OrganizationContext}, {@link SecurityUtils} and {@link MemberPermissionCheckers} all go through here, so
 * repositories, endpoints and permission checks agree on the organization.
 * <p>
 * Access means a membership, or managing the association the organization belongs to (or one above it, see
 * {@link VerbandAccess}); deleted organizations are never accessible. Every such decision, for the list of accessible
 * organizations as for a single one, goes through {@link #grantsAccess}, so a further kind of access that belongs into
 * that list is added there and nowhere else.
 * <p>
 * A platform admin ({@link PlatformAdminAccess}) may also act in any organization that is not deleted. That access is
 * decided for a single organization only ({@link #canAccess}, a requested slug): it never adds to the list of
 * accessible organizations, which would otherwise be every organization there is, and never picks a default.
 */
@ApplicationScoped
public class OrganizationResolver {

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    VerbandAccess verbandAccess;

    @Inject
    PlatformAdminAccess platformAdminAccess;

    /**
     * Resolves the organization a request acts in.
     * <ol>
     * <li>With a requested slug: the accessible organization with that slug.</li>
     * <li>Otherwise the organization the member last selected, if they still have access to it.</li>
     * <li>Otherwise the organization of their oldest membership. An organization reached through an association only is
     * never picked on its own: a manager without a membership selects one first, and until then has none.</li>
     * </ol>
     *
     * @param member
     *            the member behind the request
     * @param requestedSlug
     *            the slug from the request, see {@link RequestedOrganization#slug()}
     *
     * @throws OrganizationNotAccessibleException
     *             (403) if a slug is requested that is unknown or not accessible to the member
     * @throws NoOrganizationAccessException
     *             (403) if the member has no accessible organization at all
     */
    public Organization resolve(Member member, Optional<String> requestedSlug) {
        return resolve(member, requestedSlug, platformAdminAccess.isPlatformAdmin(member));
    }

    /**
     * Like {@link #resolve(Member, Optional)}, for code outside the HTTP request of the caller (the upgrade of a
     * WebSocket), which has to say itself whether the member is a platform admin.
     *
     * @param platformAdmin
     *            whether the member is a platform admin, see {@link PlatformAdminAccess}
     */
    public Organization resolve(Member member, Optional<String> requestedSlug, boolean platformAdmin) {
        if (requestedSlug.isPresent()) {
            // Only the requested organization is read, and decided on like any in the list of accessible ones.
            String slug = requestedSlug.get();
            Organization requested = organizationRepository.findBySlug(slug);
            if (!canAccess(member, requested, platformAdmin)) {
                throw new OrganizationNotAccessibleException(slug);
            }
            return requested;
        }

        List<Organization> accessible = accessibleOrganizations(member);

        // Compared by id, so the stored selection's lazy proxy is never initialized: a deleted or foreign
        // organization behind it stays untouched.
        Organization last = member.getLastOrganization();
        if (last != null) {
            Optional<Organization> stillAccessible = byId(accessible, last.getId());
            if (stillAccessible.isPresent()) {
                return stillAccessible.get();
            }
        }

        return member.getMemberships()
                .stream()
                .sorted(Comparator.comparing(membership -> membership.id))
                .map(membership -> byId(accessible, organizationIdOf(membership)))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new NoOrganizationAccessException("Member is not assigned to an organization"));
    }

    /**
     * The organizations the member may act in, sorted by name the German way (so "Ä" sorts with "A"): those of their
     * memberships and those of the associations they manage, including all sub-associations.
     * <p>
     * Loaded by the ids of the memberships, never through the memberships' organizations themselves: those are lazy
     * proxies, and initializing one of a deleted organization fails, since {@link Organization} hides deleted rows.
     */
    public List<Organization> accessibleOrganizations(Member member) {
        Set<Long> ids = membershipOrganizationIds(member);
        Set<Long> verbandIds = verbandAccess.managedVerbandIds(member);
        List<Organization> organizations;
        if (ids.isEmpty() && verbandIds.isEmpty()) {
            return List.of();
        } else if (verbandIds.isEmpty()) {
            organizations = organizationRepository.list("id in ?1", ids);
        } else if (ids.isEmpty()) {
            organizations = organizationRepository.list("verband.id in ?1", verbandIds);
        } else {
            organizations = organizationRepository.list("id in ?1 or verband.id in ?2", ids, verbandIds);
        }
        Collator collator = Collator.getInstance(Locale.GERMAN);
        return organizations.stream()
                .filter(organization -> grantsAccess(organization, ids, verbandIds))
                .sorted(Comparator.comparing(Organization::getName, collator))
                .toList();
    }

    /**
     * Whether the member may act in the given organization: the same decision as {@link #accessibleOrganizations}, made
     * for this one organization without loading the others, or any organization that is not deleted for the platform
     * admin behind the current request.
     */
    public boolean canAccess(Member member, Organization organization) {
        return canAccess(member, organization, platformAdminAccess.isPlatformAdmin(member));
    }

    private boolean canAccess(Member member, Organization organization, boolean platformAdmin) {
        if (organization == null || !isActive(organization)) {
            return false;
        }
        return platformAdmin || grantsAccess(organization, membershipOrganizationIds(member),
                verbandAccess.managedVerbandIds(member));
    }

    /**
     * The rule behind every access decision: an organization that is not deleted, with a membership of the member or
     * belonging to an association they manage (including all sub-associations).
     */
    private static boolean grantsAccess(Organization organization, Set<Long> membershipOrganizationIds,
            Set<Long> managedVerbandIds) {
        if (!isActive(organization)) {
            return false;
        }
        // Reading the id leaves the lazy association uninitialized.
        return membershipOrganizationIds.contains(organization.getId())
                || organization.getVerband() != null && managedVerbandIds.contains(organization.getVerband().getId());
    }

    private static Set<Long> membershipOrganizationIds(Member member) {
        return member.getMemberships()
                .stream()
                .map(OrganizationResolver::organizationIdOf)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static Optional<Organization> byId(List<Organization> organizations, Long organizationId) {
        return organizations.stream()
                .filter(organization -> Objects.equals(organization.getId(), organizationId))
                .findFirst();
    }

    /** The id of the membership's organization; reading the id leaves its lazy proxy uninitialized. */
    private static Long organizationIdOf(MemberOrganization membership) {
        return membership.getOrganization().getId();
    }

    private static boolean isActive(Organization organization) {
        return organization.getDeletedAt() == null;
    }
}
