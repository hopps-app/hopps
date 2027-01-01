package app.hopps.whatsapp.api;

import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

/**
 * Answers 404 on every {@link WhatsAppFeature} endpoint unless the operator set {@code HOPPS_WHATSAPP_ENABLED=true}.
 */
public class WhatsAppFeatureFilter {

    @ConfigProperty(name = "hopps.whatsapp.enabled")
    boolean enabled;

    @WhatsAppFeature
    @ServerRequestFilter
    public Response rejectWhileDisabled() {
        return enabled ? null : Response.status(Response.Status.NOT_FOUND).build();
    }
}
