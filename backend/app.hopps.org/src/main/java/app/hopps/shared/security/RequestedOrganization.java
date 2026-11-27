package app.hopps.shared.security;

import io.vertx.core.http.HttpServerRequest;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * The organization the current request asks to act in, named by its slug in the {@value #HEADER} header. Whether the
 * caller may act there is not decided here but by {@link OrganizationResolver}.
 */
@RequestScoped
public class RequestedOrganization {

    public static final String HEADER = "X-Hopps-Organization";

    @Inject
    Instance<HttpServerRequest> httpServerRequest;

    /**
     * The requested slug, trimmed; empty if the header is missing or blank, or if no HTTP request is active (e.g. a
     * scheduled job or a WebSocket message).
     */
    public Optional<String> slug() {
        return currentRequest()
                .map(request -> request.getHeader(HEADER))
                .map(String::trim)
                .filter(slug -> !slug.isEmpty());
    }

    private Optional<HttpServerRequest> currentRequest() {
        if (!httpServerRequest.isResolvable()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(httpServerRequest.get());
        } catch (RuntimeException e) {
            // The producer has no routing context outside an HTTP request and fails instead of returning null.
            return Optional.empty();
        }
    }
}
