package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Organization;
import app.hopps.verband.service.VerbandAccess;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;

import java.util.EnumSet;
import java.util.Set;

/**
 * The one place that answers what a member may do. Permissions come from the {@link Role} a member holds in an
 * organization ({@link Member#getRole(Organization)}), which is organization-wide for now — there is no bommel-level
 * override — plus all of the owner's permissions for a manager of the organization's association or of one above it
 * ({@link VerbandAccess}).
 */
@ApplicationScoped
public class AccessService {

    @Inject
    VerbandAccess verbandAccess;

    /**
     * What the member may do in the organization: the permissions of their role there, if they are a member, together
     * with all of the owner's permissions if they manage the organization's association or one above it. The two add
     * up, so a manager who is also a viewer of the organization still acts as its owner.
     *
     * @param member
     *            the member asking
     * @param organization
     *            the organization the request acts in
     *
     * @return the permissions, empty if the member has neither a membership nor association access there
     */
    public Set<Permission> permissions(Member member, Organization organization) {
        Set<Permission> permissions = member.getRole(organization)
                .map(Role::getPermissions)
                .orElseGet(() -> EnumSet.noneOf(Permission.class));
        Set<Permission> ownerPermissions = Role.OWNER.getPermissions();
        if (!permissions.containsAll(ownerPermissions) && verbandAccess.managesOrganization(member, organization)) {
            permissions.addAll(ownerPermissions);
        }
        return permissions;
    }

    /**
     * @throws ForbiddenException
     *             if the member lacks the permission on the organization
     */
    public void require(Member member, Permission permission, Organization organization) {
        if (!permissions(member, organization).contains(permission)) {
            throw new ForbiddenException("Missing permission " + permission);
        }
    }
}
