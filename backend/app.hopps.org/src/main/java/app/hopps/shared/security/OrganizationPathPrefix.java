package app.hopps.shared.security;

import io.quarkus.vertx.http.runtime.filters.Filters;
import io.quarkus.vertx.http.runtime.security.SecurityHandlerPriorities;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.inject.ConfigProperty;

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
 * The slug is also put into the request header {@value #SLUG_HEADER}, for the WebSocket upgrade, which only sees the
 * HTTP request.
 * <p>
 * The prefix is taken once per request: after the reroute, a path that again starts with {@code /v/} is an ordinary
 * (unknown) path.
 * <p>
 * With {@code quarkus.http.root-path} set (say {@code /api}), the prefix follows the root path, just like every other
 * path of the API: {@code /api/v/buehnefrei-ev/transactions} is served as {@code /api/transactions}. Clients put the
 * prefix right behind their base URL, which includes the root path. A prefix in front of the root path is not taken.
 */
@ApplicationScoped
public class OrganizationPathPrefix {

    /** Routing context key of the slug taken from the prefix. */
    static final String SLUG_KEY = OrganizationPathPrefix.class.getName() + ".slug";

    /**
     * Request header that carries the slug taken from the prefix, for code that sees the HTTP request but not its
     * routing context (the upgrade of a WebSocket, see {@link RequestedOrganization#slugOf}). Set only by this filter:
     * a value sent by the client is removed first.
     */
    static final String SLUG_HEADER = "X-Hopps-Requested-Organization";

    /** Above every security handler, including host validation, so they all run on the rerouted path only. */
    static final int PRIORITY = SecurityHandlerPriorities.HOST_VALIDATION + 100;

    /** {@code quarkus.http.root-path} without the trailing slash: empty when the API is served at {@code /}. */
    private final String rootPath;

    OrganizationPathPrefix(@ConfigProperty(name = "quarkus.http.root-path", defaultValue = "/") String rootPath) {
        this.rootPath = normalizedRootPath(rootPath);
    }

    void register(@Observes Filters filters) {
        filters.register(this::handle, PRIORITY);
    }

    void handle(RoutingContext routingContext) {
        if (routingContext.get(SLUG_KEY) != null) {
            routingContext.next();
            return;
        }
        routingContext.request().headers().remove(SLUG_HEADER);
        String path = routingContext.normalizedPath();
        String prefix = rootPath + RequestedOrganization.PREFIX;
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
        String rest = rootPath + path.substring(slugEnd);
        String query = routingContext.request().query();

        routingContext.put(SLUG_KEY, slug);
        routingContext.request().headers().set(SLUG_HEADER, slug);
        routingContext.reroute(query == null ? rest : rest + "?" + query);
    }

    /** "/" becomes "", "api/" becomes "/api": the form in which the root path is put in front of a path. */
    static String normalizedRootPath(String path) {
        String result = path == null ? "" : path.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result.isEmpty() || result.startsWith("/") ? result : "/" + result;
    }
}
