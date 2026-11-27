package app.hopps.shared.security;

import io.quarkus.vertx.http.runtime.CurrentVertxRequest;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * The organization the current request asks to act in, named by its slug in the {@value #HEADER} header. Whether the
 * caller may act there is not decided here but by {@link OrganizationResolver}.
 */
@RequestScoped
public class RequestedOrganization {

    public static final String HEADER = "X-Hopps-Organization";

    /**
     * Holds the routing context of the HTTP request being served, or null when the request context belongs to something
     * else (a job, an event handler, a test calling a service). Injecting {@code HttpServerRequest} instead would fail
     * there: its producer may not return null, and it only runs on the first call to the proxy.
     */
    @Inject
    CurrentVertxRequest currentVertxRequest;

    /**
     * The requested slug, trimmed; empty if the header is missing or blank, or if no HTTP request is active (e.g. a
     * scheduled job or a WebSocket message).
     */
    public Optional<String> slug() {
        RoutingContext routingContext = currentVertxRequest.getCurrent();
        if (routingContext == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(routingContext.request().getHeader(HEADER))
                .map(String::trim)
                .filter(slug -> !slug.isEmpty());
    }
}
