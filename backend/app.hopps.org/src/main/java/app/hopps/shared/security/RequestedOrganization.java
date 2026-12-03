package app.hopps.shared.security;

import io.quarkus.vertx.http.runtime.CurrentVertxRequest;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * The organization the current request asks to act in, named by its slug in the path prefix {@value #PREFIX}{slug}
 * (e.g. {@code /v/buehnefrei-ev/transactions}). {@link OrganizationPathPrefix} takes the prefix off before the request
 * is routed. Whether the caller may act there is not decided here but by {@link OrganizationResolver}.
 */
@RequestScoped
public class RequestedOrganization {

    /** Start of the path prefix that names the organization, followed by its slug and the usual path. */
    public static final String PREFIX = "/v/";

    /**
     * Holds the routing context of the HTTP request being served, or null when the request context belongs to something
     * else (a job, an event handler, a test calling a service). Injecting {@code HttpServerRequest} instead would fail
     * there: its producer may not return null, and it only runs on the first call to the proxy.
     */
    @Inject
    CurrentVertxRequest currentVertxRequest;

    /**
     * The requested slug; empty if the path has no prefix, or if no HTTP request is active (e.g. a scheduled job or a
     * WebSocket message).
     */
    public Optional<String> slug() {
        RoutingContext routingContext = currentVertxRequest.getCurrent();
        if (routingContext == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(routingContext.<String> get(OrganizationPathPrefix.SLUG_KEY));
    }

    /**
     * The slug requested by the prefix of the given HTTP request, for code that has the request but no request context,
     * such as the upgrade of a WebSocket ({@code /v/{slug}/ws/…}); empty without a prefix.
     */
    public static Optional<String> slugOf(HttpServerRequest request) {
        return Optional.ofNullable(request.getHeader(OrganizationPathPrefix.SLUG_HEADER));
    }
}
