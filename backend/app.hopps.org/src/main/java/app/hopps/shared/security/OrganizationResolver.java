package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The one place that decides which organization a request acts in, and which organizations a member may act in at all.
 * {@link OrganizationContext}, {@link SecurityUtils} and {@link MemberPermissionCheckers} all go through here, so
 * repositories, endpoints and permission checks agree on the organization.
 * <p>
 * Access means membership for now; deleted organizations are never accessible. Every decision goes through
 * {@link #accessibleOrganizations(Member)}, so a further kind of access is added there and nowhere else.
 */
@ApplicationScoped
public class OrganizationResolver {

    @Inject
    OrganizationRepository organizationRepository;

    /**
     * Resolves the organization a request acts in.
     * <ol>
     * <li>With a requested slug: the accessible organization with that slug.</li>
     * <li>Otherwise the organization the member last selected, if they still have access to it.</li>
     * <li>Otherwise the organization of their oldest membership.</li>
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
        List<Organization> accessible = accessibleOrganizations(member);

        if (requestedSlug.isPresent()) {
            String slug = requestedSlug.get();
            return accessible.stream()
                    .filter(organization -> slug.equals(organization.getSlug()))
                    .findFirst()
                    .orElseThrow(() -> new OrganizationNotAccessibleException(slug));
        }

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
     * The organizations the member may act in, sorted by name the German way (so "Ä" sorts with "A").
     * <p>
     * Loaded by the ids of the memberships, never through the memberships' organizations themselves: those are lazy
     * proxies, and initializing one of a deleted organization fails, since {@link Organization} hides deleted rows.
     */
    public List<Organization> accessibleOrganizations(Member member) {
        List<Long> ids = member.getMemberships()
                .stream()
                .map(OrganizationResolver::organizationIdOf)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Collator collator = Collator.getInstance(Locale.GERMAN);
        return organizationRepository.list("id in ?1", ids)
                .stream()
                .filter(OrganizationResolver::isActive)
                .sorted(Comparator.comparing(Organization::getName, collator))
                .toList();
    }

    /** Whether the member may act in the given organization. */
    public boolean canAccess(Member member, Organization organization) {
        return organization != null && byId(accessibleOrganizations(member), organization.getId()).isPresent();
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
