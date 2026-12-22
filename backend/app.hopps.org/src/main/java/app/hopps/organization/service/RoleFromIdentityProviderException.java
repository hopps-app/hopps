package app.hopps.organization.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Map;

/**
 * The membership's role comes from a group at the identity provider (Authentik role groups), so it can be neither
 * changed nor removed in hopps: the next login would set it again. Answered as 409 Conflict with the stable code
 * {@link #CODE} in the same {@code {code, message}} shape as the other coded errors.
 */
public class RoleFromIdentityProviderException extends ClientErrorException {

    public static final String CODE = "ROLE_FROM_IDENTITY_PROVIDER";

    public RoleFromIdentityProviderException() {
        super("The role comes from a group at the identity provider",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "This role comes from a group at the identity provider. Change the group there."))
                        .build());
    }
}
