package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Request-scoped context that provides the organization the current request acts in, as decided by
 * {@link OrganizationResolver} (path prefix {@value RequestedOrganization#PREFIX}{slug}, else the member's default).
 * This is used by repositories to scope queries to that organization.
 */
@RequestScoped
public class OrganizationContext {
    public static final String ORGANIZATION_NOT_FOUND = "Organization not found";

    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    MemberRepository memberRepository;

    @Inject
    SecurityUtils securityUtils;

    @Inject
    OrganizationResolver organizationResolver;

    @Inject
    RequestedOrganization requestedOrganization;

    private Organization cachedOrganization;
    private Member cachedMember;
    private boolean organizationResolved = false;

    /**
     * Returns the organization the current request acts in, or null if the caller has none.
     *
     * @throws OrganizationNotAccessibleException
     *             (403) if the request names an organization the caller may not act in
     */
    public Organization getCurrentOrganization() {
        if (!organizationResolved) {
            resolveOrganization();
        }
        return cachedOrganization;
    }

    /**
     * Returns the organization of the request, as long as it is the one named by an organization id in the request
     * path. Any other id is answered like an unknown one (404), so the answer never tells whether a foreign
     * organization exists.
     *
     * @throws NotFoundException
     *             (404, text/plain {@value #ORGANIZATION_NOT_FOUND}) if the id is not the organization of the request,
     *             or the request has none
     */
    public Organization requireCurrentOrganization(long organizationId) {
        return requireCurrentOrganization(organizationId, ORGANIZATION_NOT_FOUND);
    }

    /**
     * Like {@link #requireCurrentOrganization(long)}, with the endpoint's own 404 text, so that a foreign id gets
     * exactly the answer an unknown one gets there.
     */
    public Organization requireCurrentOrganization(long organizationId, String notFoundMessage) {
        Organization current = getCurrentOrganization();
        if (current == null || current.getId() != organizationId) {
            throw new NotFoundException(Response.status(Response.Status.NOT_FOUND)
                    .entity(notFoundMessage)
                    .type(MediaType.TEXT_PLAIN)
                    .build());
        }
        return current;
    }

    /**
     * Returns the member behind the current request, or null if there is none (anonymous, or no member for the login).
     */
    public Member getCurrentMember() {
        if (!organizationResolved) {
            resolveOrganization();
        }
        return cachedMember;
    }

    /**
     * Returns the current user's organization ID, or null if not found.
     */
    public Long getCurrentOrganizationId() {
        Organization org = getCurrentOrganization();
        return org != null ? org.getId() : null;
    }

    private void resolveOrganization() {
        organizationResolved = true;

        if (securityIdentity.isAnonymous()) {
            return;
        }

        String keycloakId = KeycloakPrincipals.keycloakId(securityIdentity.getPrincipal());
        Member member = memberRepository.findByKeycloakId(keycloakId);
        if (member == null) {
            return;
        }
        cachedMember = member;

        // Requests that only ever scope by organization never touch SecurityUtils, so this path has to record the
        // login too — otherwise someone who only visits, say, the transactions page would stay INVITED forever.
        securityUtils.recordAuthentication(member);

        try {
            cachedOrganization = organizationResolver.resolve(member, requestedOrganization.slug());
        } catch (NoOrganizationAccessException e) {
            // No organization to act in: callers get null, as before.
            cachedOrganization = null;
        } catch (OrganizationNotAccessibleException e) {
            // A requested but inaccessible organization must never fall back to another one, nor turn into a null
            // that a later call would quietly accept: every call within this request fails the same way.
            organizationResolved = false;
            throw e;
        }

        // Same here for the membership: whoever works in an organization has taken up their invitation to it.
        securityUtils.recordActivity(member, cachedOrganization);
    }
}
