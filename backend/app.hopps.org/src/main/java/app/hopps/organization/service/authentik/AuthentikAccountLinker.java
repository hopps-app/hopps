package app.hopps.organization.service.authentik;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.organization.service.PersistMemberDelegate;
import app.hopps.shared.domain.EmailAddress;
import app.hopps.shared.tenancy.TenancyService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import jakarta.persistence.LockModeType;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brings the member behind an Authentik token in line with Authentik before the request looks them up: links a pending
 * invitation to the account that logs in, and gives or takes the role their Authentik groups map to. Runs only with
 * Authentik, for accounts the operator manages ({@code provisioning=external}) or role groups
 * ({@link AuthentikSettings}).
 * <p>
 * <b>Linking:</b> with external accounts an invitation may not know the person's Authentik account yet. Their first
 * login links it: the member with the token's email and no account yet gets the token's {@code sub}, from then on the
 * only key. The email counts only if Authentik marks it as verified, or the operator says to trust it.
 * <p>
 * <b>Role groups</b> (single-tenant installations only): someone in a mapped group gets the strongest mapped role in
 * the organization, as a membership marked as coming from the identity provider. Such a membership follows the groups:
 * another group changes its role, no mapped group removes it. Memberships from invitations or the setup stay as they
 * are, and the last owner is never taken out.
 * <p>
 * Runs once per token (by its issue time), so in effect at every login and token refresh, in its own transaction.
 * Failures are logged, not thrown: the request goes on with the member as they are.
 */
@ApplicationScoped
public class AuthentikAccountLinker {

    private static final Logger LOG = LoggerFactory.getLogger(AuthentikAccountLinker.class);

    @Inject
    AuthentikSettings settings;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    PersistMemberDelegate persistMemberDelegate;

    @Inject
    TenancyService tenancyService;

    /** Issue time of the last token handled per {@code sub}, so a token is handled once and not on every request. */
    private final Map<String, Long> handledTokens = new ConcurrentHashMap<>();

    /** Whether anything here applies to the installation. */
    public boolean isActive() {
        return settings.isExternal() || settings.hasRoleGroups();
    }

    /**
     * Links and updates the member behind the token, see the class description. Does nothing if nothing applies, the
     * token was handled before or carries no {@code sub}.
     */
    public void onRequest(JsonWebToken token) {
        if (token == null || !isActive()) {
            return;
        }
        String sub = token.getSubject();
        if (sub == null || sub.isBlank()) {
            return;
        }
        // A token without an issue time (0) cannot be told apart from the next one, so it is handled on every request.
        long issuedAt = token.getIssuedAtTime();
        Long handled = handledTokens.get(sub);
        if (issuedAt != 0 && handled != null && handled == issuedAt) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> sync(token, sub));
            handledTokens.put(sub, issuedAt);
        } catch (RuntimeException e) {
            LOG.warn("Could not bring member {} in line with Authentik", sub, e);
        }
    }

    void sync(JsonWebToken token, String sub) {
        Member member = memberRepository.findByKeycloakId(sub);
        if (member == null && settings.isExternal()) {
            member = linkInvitation(token, sub);
        }
        if (!settings.hasRoleGroups()) {
            return;
        }
        Optional<Organization> organization = tenancyService.singleOrganization();
        if (organization.isEmpty()) {
            return;
        }
        Optional<Role> role = settings.roleFor(token.getGroups());
        if (member == null) {
            if (role.isEmpty()) {
                return;
            }
            member = createMember(token, sub);
            if (member == null) {
                return;
            }
        }
        applyRole(member, organization.get(), role);
    }

    /**
     * Links the member invited under the token's email who has no account yet. A member linked to another account is
     * left alone: the email moved to another account at Authentik, which hopps does not follow.
     *
     * @return the linked member, or null if there is none to link
     */
    private Member linkInvitation(JsonWebToken token, String sub) {
        Optional<String> email = trustedEmail(token);
        if (email.isEmpty()) {
            return null;
        }
        Member invited = memberRepository.findByEmailIgnoreCase(email.get());
        if (invited == null) {
            return null;
        }
        if (invited.getKeycloakId() != null) {
            LOG.warn("Not linking account {}: member {} with its email is linked to another account", sub,
                    invited.id);
            return null;
        }
        Member locked = memberRepository.findById(invited.id, LockModeType.PESSIMISTIC_WRITE);
        if (locked == null || locked.getKeycloakId() != null) {
            return null;
        }
        locked.setKeycloakId(sub);
        LOG.info("Linked member {} to Authentik account {} on their first login", locked.id, sub);
        return locked;
    }

    /**
     * Creates the member for someone whose Authentik group gives them a role but who is not in hopps yet.
     *
     * @return the new member, or null if the token has no email hopps can trust or the email belongs to a member linked
     *         to another account
     */
    private Member createMember(JsonWebToken token, String sub) {
        Optional<String> email = trustedEmail(token);
        if (email.isEmpty()) {
            return null;
        }
        if (memberRepository.findByEmailIgnoreCase(email.get()) != null) {
            LOG.warn("Not creating a member for account {}: its email belongs to a member of another account", sub);
            return null;
        }
        Member member = new Member();
        member.setKeycloakId(sub);
        member.setEmail(email.get());
        member.setFirstName(firstNonBlank(claim(token, "given_name"), claim(token, "name"),
                claim(token, "preferred_username"), localPart(email.get())));
        member.setLastName(firstNonBlank(claim(token, "family_name"), "-"));
        member.setStatus(MemberStatus.ACTIVE);
        memberRepository.persist(member);
        LOG.info("Created member {} for Authentik account {} from its groups", member.id, sub);
        return member;
    }

    /**
     * Gives the member the role their groups map to, takes it away, or leaves a membership alone that did not come from
     * the groups.
     */
    private void applyRole(Member member, Organization organization, Optional<Role> role) {
        Optional<MemberOrganization> membership = member.membershipIn(organization);
        if (membership.isEmpty()) {
            role.ifPresent(granted -> {
                MemberOrganization added = member.addOrganization(organization, granted);
                added.setRoleFromIdentityProvider(true);
                if (member.getLastOrganization() == null) {
                    member.setLastOrganization(organization);
                }
                LOG.info("Member {} is {} in organization {} by their Authentik group", member.id, granted,
                        organization.getSlug());
            });
            return;
        }
        MemberOrganization current = membership.get();
        if (!current.isRoleFromIdentityProvider() || role.equals(Optional.of(current.getRole()))) {
            return;
        }
        if (current.getRole() == Role.OWNER && isLastOwner(member, organization)) {
            LOG.warn("Member {} is no longer in the owner group, but stays owner of {} as its last owner", member.id,
                    organization.getSlug());
            return;
        }
        if (role.isPresent()) {
            LOG.info("Member {} is now {} in organization {} by their Authentik group (was {})", member.id, role.get(),
                    organization.getSlug(), current.getRole());
            current.setRole(role.get());
        } else {
            LOG.info("Member {} is in no mapped Authentik group any more, removing them from organization {}",
                    member.id, organization.getSlug());
            persistMemberDelegate.removeMembership(member.id, organization);
        }
    }

    private boolean isLastOwner(Member member, Organization organization) {
        organizationRepository.lockForOwnerChange(organization);
        return !organizationRepository.belongsToVerband(organization)
                && organizationRepository.countOwnersExcept(organization, member) == 0;
    }

    /** The token's email, normalized, if Authentik marks it as verified or the operator trusts it anyway. */
    private Optional<String> trustedEmail(JsonWebToken token) {
        String email = claim(token, "email");
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        if (!settings.trustUnverifiedEmail() && !isTrue(token.getClaim("email_verified"))) {
            LOG.info("Ignoring the email of account {}: Authentik does not mark it as verified", token.getSubject());
            return Optional.empty();
        }
        return Optional.of(EmailAddress.normalize(email));
    }

    private static boolean isTrue(Object value) {
        return Boolean.TRUE.equals(value) || JsonValue.TRUE.equals(value)
                || (value instanceof String text && Boolean.parseBoolean(text));
    }

    private static String claim(JsonWebToken token, String name) {
        Object value = token.getClaim(name);
        if (value instanceof JsonString json) {
            return json.getString();
        }
        return value instanceof String text ? text : null;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String localPart(String email) {
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : email;
    }

    /** For tests: forget which tokens were handled. */
    void forgetHandledTokens() {
        handledTokens.clear();
    }
}
