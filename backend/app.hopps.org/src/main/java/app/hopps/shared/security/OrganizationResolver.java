package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.organization.domain.Organization;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The one place that decides which organization a request acts in, and which organizations a member may act in at all.
 * {@link OrganizationContext}, {@link SecurityUtils} and {@link MemberPermissionCheckers} all go through here, so
 * repositories, endpoints and permission checks agree on the organization.
 * <p>
 * Access means membership for now; deleted organizations are never accessible.
 */
@ApplicationScoped
public class OrganizationResolver {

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
        if (requestedSlug.isPresent()) {
            String slug = requestedSlug.get();
            return member.getMemberships()
                    .stream()
                    .map(MemberOrganization::getOrganization)
                    .filter(organization -> slug.equals(organization.getSlug()))
                    .filter(OrganizationResolver::isActive)
                    .findFirst()
                    .orElseThrow(() -> new OrganizationNotAccessibleException(slug));
        }

        // Compared by id against the memberships, so the stored selection's lazy proxy is never initialized: a
        // deleted or foreign organization behind it stays untouched.
        Organization last = member.getLastOrganization();
        if (last != null) {
            Optional<Organization> stillAccessible = accessible(member, last.getId());
            if (stillAccessible.isPresent()) {
                return stillAccessible.get();
            }
        }

        return member.getMemberships()
                .stream()
                .filter(membership -> isActive(membership.getOrganization()))
                .min(Comparator.comparing(membership -> membership.id))
                .map(MemberOrganization::getOrganization)
                .orElseThrow(() -> new NoOrganizationAccessException("Member is not assigned to an organization"));
    }

    /** The organizations the member may act in, sorted by name. */
    public List<Organization> accessibleOrganizations(Member member) {
        return member.getOrganizations()
                .stream()
                .filter(OrganizationResolver::isActive)
                .sorted(Comparator.comparing(Organization::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Whether the member may act in the given organization. */
    public boolean canAccess(Member member, Organization organization) {
        return organization != null && accessible(member, organization.getId()).isPresent();
    }

    private static Optional<Organization> accessible(Member member, Long organizationId) {
        return member.getOrganizations()
                .stream()
                .filter(own -> Objects.equals(own.getId(), organizationId))
                .filter(OrganizationResolver::isActive)
                .findFirst();
    }

    private static boolean isActive(Organization organization) {
        return organization.getDeletedAt() == null;
    }
}
