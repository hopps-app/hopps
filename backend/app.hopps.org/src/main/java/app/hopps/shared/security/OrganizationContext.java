package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

/**
 * Request-scoped context that provides the organization the current request acts in, as decided by
 * {@link OrganizationResolver} (path prefix {@value RequestedOrganization#PREFIX}{slug}, else the member's default).
 * This is used by repositories to scope queries to that organization.
 */
@RequestScoped
public class OrganizationContext {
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
    }
}
