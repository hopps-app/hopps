package app.hopps.chatbot.hoppler.shared.org;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.Optional;

/**
 * What Hoppler needs to know about the logged-in user from org. An account without an organization is not an error for
 * Hoppler: the report is stored without a Verein. Connection problems are not caught and surface as exceptions.
 */
@ApplicationScoped
public class OrgUserGateway {

    private final OrgUserClient client;

    public OrgUserGateway(@RestClient OrgUserClient client) {
        this.client = client;
    }

    /** The organization of the caller whose token is on the current request, or empty if there is none. */
    public Optional<UserOrganization> findMyOrganization() {
        try {
            return Optional.ofNullable(client.getMyOrganization());
        } catch (WebApplicationException e) {
            int status = e.getResponse().getStatus();
            if (status == 403 || status == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
