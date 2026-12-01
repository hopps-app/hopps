package app.hopps.shared.security;

import io.quarkus.vertx.http.runtime.filters.Filters;
import io.quarkus.vertx.http.runtime.security.SecurityHandlerPriorities;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * Takes the organization a request acts in from the path prefix {@code /v/{slug}} and serves the request as if it had
 * been sent to the rest of the path: {@code GET /v/buehnefrei-ev/transactions} is handled as {@code GET /transactions}
 * in buehnefrei-ev.
 * <p>
 * Runs as the first HTTP filter, before host validation, CORS, authentication and the {@code quarkus.http.auth.*}
 * permission policies, and reroutes the request to the path without the prefix. All of those, the JAX-RS filters, the
 * permission checkers and the resource matching then only ever see the plain path, so a prefixed request gets exactly
 * the same security treatment as an unprefixed one. The slug is kept in the routing context, where
 * {@link RequestedOrganization} reads it; whether the caller may act in that organization is decided later by
 * {@link OrganizationResolver}.
 * <p>
 * The prefix is taken once per request: after the reroute, a path that again starts with {@code /v/} is an ordinary
 * (unknown) path.
 */
@ApplicationScoped
public class OrganizationPathPrefix {

    /** Routing context key of the slug taken from the prefix. */
    static final String SLUG_KEY = OrganizationPathPrefix.class.getName() + ".slug";

    /** Above every security handler, including host validation, so they all run on the rerouted path only. */
    static final int PRIORITY = SecurityHandlerPriorities.HOST_VALIDATION + 100;

    void register(@Observes Filters filters) {
        filters.register(this::handle, PRIORITY);
    }

    void handle(RoutingContext routingContext) {
        if (routingContext.get(SLUG_KEY) != null) {
            routingContext.next();
            return;
        }
        String path = routingContext.normalizedPath();
        String prefix = RequestedOrganization.PREFIX;
        if (path == null || !path.startsWith(prefix)) {
            routingContext.next();
            return;
        }
        int slugEnd = path.indexOf('/', prefix.length());
        if (slugEnd <= prefix.length()) {
            // "/v/" alone, "/v//…" or "/v/{slug}" without a path: nothing to serve, left to the 404 of the router.
            routingContext.next();
            return;
        }
        String slug = path.substring(prefix.length(), slugEnd);
        String rest = path.substring(slugEnd);
        String query = routingContext.request().query();

        routingContext.put(SLUG_KEY, slug);
        routingContext.reroute(query == null ? rest : rest + "?" + query);
    }
}
