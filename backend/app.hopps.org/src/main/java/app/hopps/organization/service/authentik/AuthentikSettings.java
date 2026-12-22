package app.hopps.organization.service.authentik;

import app.hopps.member.domain.Role;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * How hopps works with an Authentik ({@code app.hopps.org.auth.provider=authentik}): who manages the accounts, and
 * which Authentik groups give which role in hopps.
 * <p>
 * <b>Provisioning:</b> {@code managed} (default) lets hopps create accounts for registrations and invitations, and
 * delete the ones it created, with an API token that may view, create and delete users. {@code external} leaves the
 * accounts to the operator alone: hopps never creates or deletes one. An invitation only looks the account up (with a
 * token that may view users, or without any token at all) and links it, and a person who logs in is linked to their
 * pending invitation by email.
 * <p>
 * <b>Role groups:</b> each assignable role can be bound to an Authentik group. Someone in such a group gets that role
 * in the organization of a single-tenant installation when they log in, and loses it again when they leave the group.
 * Someone in several of them gets the strongest role.
 */
@ApplicationScoped
public class AuthentikSettings {

    /** Who manages the accounts at Authentik. */
    public enum Provisioning {
        /** hopps creates and deletes accounts. */
        MANAGED,
        /** The operator manages the accounts; hopps only links them. */
        EXTERNAL
    }

    /** Strongest first: a person in several mapped groups gets the first role here they qualify for. */
    private static final Role[] ROLES_BY_STRENGTH = { Role.OWNER, Role.ADMIN, Role.TREASURER, Role.VIEWER };

    @ConfigProperty(name = "app.hopps.org.auth.provider")
    String provider;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.provisioning", defaultValue = "managed")
    String provisioning;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.api-token")
    Optional<String> apiToken;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.trust-unverified-email", defaultValue = "false")
    boolean trustUnverifiedEmail;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.role-groups.owner")
    Optional<String> ownerGroup;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.role-groups.admin")
    Optional<String> adminGroup;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.role-groups.treasurer")
    Optional<String> treasurerGroup;

    @ConfigProperty(name = "app.hopps.org.auth.authentik.role-groups.viewer")
    Optional<String> viewerGroup;

    /** Whether the installation uses Authentik at all. */
    public boolean isAuthentik() {
        return "authentik".equals(provider);
    }

    /** Who manages the accounts; anything but {@code external} counts as {@code managed}. */
    public Provisioning provisioning() {
        return "external".equalsIgnoreCase(provisioning == null ? "" : provisioning.trim())
                ? Provisioning.EXTERNAL
                : Provisioning.MANAGED;
    }

    /** Whether hopps uses Authentik and leaves the accounts to the operator. */
    public boolean isExternal() {
        return isAuthentik() && provisioning() == Provisioning.EXTERNAL;
    }

    /** Whether an API token is configured, i.e. hopps may ask Authentik about its users. */
    public boolean hasApiToken() {
        return apiToken.filter(token -> !token.isBlank()).isPresent();
    }

    /**
     * Whether an email address from the token counts even if Authentik does not mark it as verified. Authentik's
     * default email mapping sends {@code email_verified: false}; trusting it anyway is only safe if people cannot
     * change their own email address at Authentik.
     */
    public boolean trustUnverifiedEmail() {
        return trustUnverifiedEmail;
    }

    /** The configured group per role, strongest role first; roles without a group are left out. */
    public Map<Role, String> roleGroups() {
        Map<Role, String> groups = new LinkedHashMap<>();
        for (Role role : ROLES_BY_STRENGTH) {
            groupOf(role).filter(group -> !group.isBlank()).ifPresent(group -> groups.put(role, group.trim()));
        }
        return groups;
    }

    /** Whether Authentik groups decide roles at all: Authentik is used and at least one role has a group. */
    public boolean hasRoleGroups() {
        return isAuthentik() && !roleGroups().isEmpty();
    }

    /**
     * The strongest role the given groups give, compared by exact group name.
     *
     * @param groups
     *            the group names from the token's {@code groups} claim
     *
     * @return the role, or empty if none of the groups is mapped
     */
    public Optional<Role> roleFor(Collection<String> groups) {
        if (groups == null || groups.isEmpty()) {
            return Optional.empty();
        }
        return roleGroups().entrySet()
                .stream()
                .filter(entry -> groups.contains(entry.getValue()))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    private Optional<String> groupOf(Role role) {
        return switch (role) {
            case OWNER -> ownerGroup;
            case ADMIN -> adminGroup;
            case TREASURER -> treasurerGroup;
            case VIEWER -> viewerGroup;
            default -> Optional.empty();
        };
    }
}
