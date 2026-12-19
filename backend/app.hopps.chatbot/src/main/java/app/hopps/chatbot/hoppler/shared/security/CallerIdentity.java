package app.hopps.chatbot.hoppler.shared.security;

import io.quarkus.security.identity.SecurityIdentity;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.Set;

/**
 * Who calls a Hoppler endpoint: a logged-in hopps user (bearer token validated by {@code quarkus-oidc}) or an anonymous
 * visitor. The identity only ever comes from the validated token, never from the request body.
 *
 * @param sub
 *            subject of the token, {@code null} when anonymous
 * @param email
 *            {@code email} claim, may be {@code null}
 * @param name
 *            {@code name} claim, may be {@code null}
 * @param roles
 *            realm roles of the token
 */
public record CallerIdentity(String sub, String email, String name, Set<String> roles) {

    public static final String ADMIN_ROLE = "admin"; // hopps admin

    private static final CallerIdentity ANONYMOUS = new CallerIdentity(null, null, null, Set.of());

    public CallerIdentity {
        roles = roles == null ? Set.of() : Set.copyOf(roles);
    }

    public static CallerIdentity anonymous() {
        return ANONYMOUS;
    }

    public static CallerIdentity from(SecurityIdentity identity) {
        if (identity == null || identity.isAnonymous()) {
            return ANONYMOUS;
        }
        if (identity.getPrincipal() instanceof JsonWebToken token) {
            return new CallerIdentity(token.getSubject(), claim(token, "email"), claim(token, "name"),
                    identity.getRoles());
        }
        return new CallerIdentity(identity.getPrincipal().getName(), null, null, identity.getRoles());
    }

    public boolean isAuthenticated() {
        return sub != null;
    }

    public boolean isAdmin() {
        return roles.contains(ADMIN_ROLE);
    }

    private static String claim(JsonWebToken token, String name) {
        Object value = token.getClaim(name);
        return value == null ? null : value.toString();
    }
}
