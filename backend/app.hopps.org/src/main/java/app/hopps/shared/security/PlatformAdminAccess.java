package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.shared.tenancy.TenancyService;
import io.quarkus.arc.Arc;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.ContextNotActiveException;
import jakarta.inject.Inject;

/**
 * Decides who is a platform admin: an account with the realm role {@value #ROLE}, the same accounts that may use the
 * admin API. A platform admin may act in every organization as its owner (support access), see
 * {@link OrganizationResolver} and {@link AccessService}.
 * <p>
 * The role of the token behind the current request is the only source: nothing is stored, so taking the role away at
 * the identity provider ends the access with the next token. A single-tenant installation has no platform admins.
 * Outside an HTTP request (jobs, event handlers) nobody is one.
 */
@ApplicationScoped
public class PlatformAdminAccess {

    /** The realm role that makes an account a platform admin; also guards the admin API. */
    public static final String ROLE = "admin";

    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    TenancyService tenancyService;

    /**
     * Whether the member is the platform admin behind the current request: the request's token carries the role and
     * belongs to this member. A member looked up for someone else (a list of members, the target of a change) is never
     * one, whatever the caller is.
     */
    public boolean isPlatformAdmin(Member member) {
        if (member == null || member.getKeycloakId() == null || !Arc.container().requestContext().isActive()) {
            return false;
        }
        try {
            return isPlatformAdmin(securityIdentity)
                    && member.getKeycloakId().equals(KeycloakPrincipals.keycloakId(securityIdentity.getPrincipal()));
        } catch (ContextNotActiveException e) {
            return false;
        }
    }

    /** Whether the identity is a platform admin, for code that has the identity but no request context. */
    public boolean isPlatformAdmin(SecurityIdentity identity) {
        return identity != null && !identity.isAnonymous() && identity.hasRole(ROLE) && !tenancyService.isSingle();
    }
}
