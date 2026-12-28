package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import io.quarkus.security.PermissionChecker;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;

/**
 * Grants the {@code @PermissionsAllowed(Permission.Names.XYZ)} checks on the REST endpoints. A permission is granted
 * when the caller's role in the organization the request acts in ({@link OrganizationResolver}) includes it
 * ({@link AccessService}); without a member or an organization, nothing is granted.
 * <p>
 * Together with {@code quarkus.security.jaxrs.deny-unannotated-endpoints=true}, every endpoint is denied unless it
 * names what it needs.
 * <p>
 * The checkers query the database, so they are {@link Blocking}: without it Quarkus calls them on the IO thread, the
 * query fails there, and Quarkus turns that failure into a plain 403 without logging it.
 */
@ApplicationScoped
public class MemberPermissionCheckers {

    @Inject
    MemberRepository memberRepository;

    @Inject
    AccessService accessService;

    @Inject
    OrganizationResolver organizationResolver;

    @Inject
    RequestedOrganization requestedOrganization;

    @PermissionChecker(Permission.Names.VIEW_BOOKKEEPING)
    @Blocking
    @ActivateRequestContext
    public boolean canViewBookkeeping(SecurityIdentity identity) {
        return isGranted(identity, Permission.VIEW_BOOKKEEPING);
    }

    @PermissionChecker(Permission.Names.EDIT_BOOKKEEPING)
    @Blocking
    @ActivateRequestContext
    public boolean canEditBookkeeping(SecurityIdentity identity) {
        return isGranted(identity, Permission.EDIT_BOOKKEEPING);
    }

    @PermissionChecker(Permission.Names.MANAGE_ORGANIZATION)
    @Blocking
    @ActivateRequestContext
    public boolean canManageOrganization(SecurityIdentity identity) {
        return isGranted(identity, Permission.MANAGE_ORGANIZATION);
    }

    @PermissionChecker(Permission.Names.MANAGE_MEMBERS)
    @Blocking
    @ActivateRequestContext
    public boolean canManageMembers(SecurityIdentity identity) {
        return isGranted(identity, Permission.MANAGE_MEMBERS);
    }

    @PermissionChecker(Permission.Names.MANAGE_ROLES)
    @Blocking
    @ActivateRequestContext
    public boolean canManageRoles(SecurityIdentity identity) {
        return isGranted(identity, Permission.MANAGE_ROLES);
    }

    @PermissionChecker(Permission.Names.MANAGE_CATEGORIES)
    @Blocking
    @ActivateRequestContext
    public boolean canManageCategories(SecurityIdentity identity) {
        return isGranted(identity, Permission.MANAGE_CATEGORIES);
    }

    @PermissionChecker(Permission.Names.MANAGE_ASSISTANT)
    @Blocking
    @ActivateRequestContext
    public boolean canManageAssistant(SecurityIdentity identity) {
        return isGranted(identity, Permission.MANAGE_ASSISTANT);
    }

    @PermissionChecker(Permission.Names.MANAGE_CATEGORY_PRESETS)
    @Blocking
    @ActivateRequestContext
    public boolean canManageCategoryPresets(SecurityIdentity identity) {
        return isGranted(identity, Permission.MANAGE_CATEGORY_PRESETS);
    }

    boolean isGranted(SecurityIdentity identity, Permission permission) {
        if (identity == null || identity.isAnonymous()) {
            return false;
        }

        Member member = memberRepository.findByKeycloakId(KeycloakPrincipals.keycloakId(identity.getPrincipal()));
        if (member == null) {
            return false;
        }

        // Same organization as OrganizationContext and SecurityUtils: the one the request asks for, else the default.
        try {
            Organization organization = organizationResolver.resolve(member, requestedOrganization.slug());
            return accessService.permissions(member, organization).contains(permission);
        } catch (NoOrganizationAccessException | OrganizationNotAccessibleException e) {
            return false;
        }
    }
}
