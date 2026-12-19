package app.hopps.chatbot.hoppler.shared.org;

import io.quarkus.oidc.token.propagation.common.AccessToken;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * org's public API, called with the token of the logged-in user (not the internal token): org decides which
 * organization that user belongs to.
 */
@Path("/organization")
@RegisterRestClient(configKey = "org-user")
@AccessToken
public interface OrgUserClient {

    /** {@code 403} (code {@code NO_ORGANIZATION_ACCESS}) when the account is not a member of any organization. */
    @GET
    @Path("/my")
    @Produces(MediaType.APPLICATION_JSON)
    UserOrganization getMyOrganization();
}
