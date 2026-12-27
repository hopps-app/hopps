package app.hopps.shared.security;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.service.authentik.AuthentikAccountLinker;
import app.hopps.verband.service.VerbandAccess;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.SecurityContext;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Security utility class for common authentication and authorization operations. Provides centralized methods for user
 * and organization retrieval.
 */
@ApplicationScoped
public class SecurityUtils {

    private static final Logger LOG = LoggerFactory.getLogger(SecurityUtils.class);

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationResolver organizationResolver;

    @Inject
    RequestedOrganization requestedOrganization;

    @Inject
    VerbandAccess verbandAccess;

    @Inject
    AuthentikAccountLinker authentikAccountLinker;

    /**
     * Retrieves the organization the current request acts in, as decided by {@link OrganizationResolver}: the one named
     * in the path prefix {@value RequestedOrganization#PREFIX}{slug}, else the member's last selected or oldest one.
     * The member's membership there counts as used from now on, see {@link #recordActivity(Member, Organization)}.
     *
     * @param securityContext
     *            the JAX-RS security context containing user principal
     *
     * @return the organization the request acts in
     *
     * @throws NoOrganizationAccessException
     *             (403, code {@code NO_ORGANIZATION_ACCESS}) if no member is linked to the token or the member has no
     *             organization
     * @throws OrganizationNotAccessibleException
     *             (403, code {@code ORGANIZATION_NOT_ACCESSIBLE}) if the request names an organization the member may
     *             not act in
     */
    public Organization getUserOrganization(SecurityContext securityContext) {
        Member member = requireMember(securityContext);
        Organization organization = organizationResolver.resolve(member, requestedOrganization.slug());
        recordActivity(member, organization);
        return organization;
    }

    /**
     * Like {@link #getUserOrganization(SecurityContext)}, but a member without a default organization gets none instead
     * of 403: a manager without any membership has no organization until they select one, yet may list what they can
     * reach.
     *
     * @return the organization the request acts in, or empty if it names none and the member has no default
     *
     * @throws NoOrganizationAccessException
     *             (403) if no member is linked to the token
     * @throws OrganizationNotAccessibleException
     *             (403) if the request names an organization the member may not act in
     */
    public Optional<Organization> findUserOrganization(SecurityContext securityContext) {
        Member member = requireMember(securityContext);
        Organization organization;
        try {
            organization = organizationResolver.resolve(member, requestedOrganization.slug());
        } catch (NoOrganizationAccessException e) {
            return Optional.empty();
        }
        recordActivity(member, organization);
        return Optional.of(organization);
    }

    /**
     * Retrieves the current authenticated user (member).
     *
     * @param securityContext
     *            the JAX-RS security context containing user principal
     *
     * @return the current user
     *
     * @throws NoOrganizationAccessException
     *             (403) if no member is linked to the token
     */
    public Member getCurrentUser(SecurityContext securityContext) {
        return requireMember(securityContext);
    }

    /**
     * Resolves the member the current token belongs to, and takes the opportunity to record that they got in — see
     * {@link #recordAuthentication(Member)}.
     *
     * @throws NoOrganizationAccessException
     *             (403) if no member is linked to the token's Keycloak id — the account exists in Keycloak, but nobody
     *             has invited it into an organization
     */
    private Member requireMember(SecurityContext securityContext) {
        if (securityContext.getUserPrincipal() instanceof JsonWebToken token) {
            // With Authentik: link a pending invitation and apply the role groups before looking the member up.
            authentikAccountLinker.onRequest(token);
        }
        String keycloakId = KeycloakPrincipals.keycloakId(securityContext.getUserPrincipal());
        Member member = memberRepository.findByKeycloakId(keycloakId);

        if (member == null) {
            throw new NoOrganizationAccessException("No member is linked to this account");
        }

        recordAuthentication(member);
        return member;
    }

    /**
     * Keeps {@link MemberStatus} honest about who can actually log in. An invited member picks their password on
     * Keycloak, which hopps never sees, and there is no callback telling us the invitation was completed — but a valid
     * token is that signal: whoever presents one has demonstrably logged in. So the first authenticated request a
     * member makes promotes them to {@link MemberStatus#ACTIVE}.
     * <p>
     * Does nothing for members that already are active, which is the overwhelmingly common case — the write happens
     * once per member, ever. It runs in its own transaction so the promotion survives whatever the surrounding request
     * does with its own (the person logged in either way), and failures are logged rather than thrown: being unable to
     * record this must not fail an otherwise fine request, and the next one tries again.
     *
     * @param member
     *            the member the current token resolved to
     */
    public void recordAuthentication(Member member) {
        if (member == null || member.getStatus() == MemberStatus.ACTIVE) {
            return;
        }

        try {
            QuarkusTransaction.requiringNew().run(() -> memberRepository.markActive(member.id));
            // Keep the instance the running request holds in sync with the row we just wrote.
            member.setStatus(MemberStatus.ACTIVE);
            LOG.info("Member {} has logged in, status is now {}", member.id, MemberStatus.ACTIVE);
        } catch (RuntimeException e) {
            LOG.warn("Could not mark member {} as active", member.id, e);
        }
    }

    /**
     * Marks the member's membership in the organization the request acts in as {@link MemberStatus#ACTIVE}: an
     * invitation counts as accepted once the person works in exactly that organization. Working in one organization
     * leaves their other memberships as they are, so the member list of an organization never tells whether an invited
     * person already had an account elsewhere.
     * <p>
     * Working in an organization of an association also takes up the member's pending appointments as a manager of that
     * association or one above it ({@link VerbandAccess#recordActivity}).
     * <p>
     * Like {@link #recordAuthentication(Member)}: nothing to do for an active membership (the common case, decided on
     * the memberships the resolver has already loaded), its own transaction, and failures are logged, not thrown.
     *
     * @param member
     *            the member behind the request
     * @param organization
     *            the organization the request acts in
     */
    public void recordActivity(Member member, Organization organization) {
        if (member == null || organization == null) {
            return;
        }
        if (organization.getVerband() != null) {
            // Reading the id leaves the lazy association uninitialized.
            verbandAccess.recordActivity(member, organization.getVerband().getId());
        }
        MemberOrganization membership = member.membershipIn(organization).orElse(null);
        if (membership == null || membership.getStatus() == MemberStatus.ACTIVE) {
            return;
        }

        try {
            QuarkusTransaction.requiringNew()
                    .run(() -> memberRepository.markMembershipActive(member.id, organization.getId()));
            // Keep the instance the running request holds in sync with the row we just wrote.
            membership.setStatus(MemberStatus.ACTIVE);
            LOG.info("Member {} works in organization {}, membership status is now {}", member.getEmail(),
                    organization.getSlug(), MemberStatus.ACTIVE);
        } catch (RuntimeException e) {
            LOG.warn("Could not mark the membership of member {} in organization {} as active", member.getEmail(),
                    organization.getSlug(), e);
        }
    }
}
