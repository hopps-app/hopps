package app.hopps.organization.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The person or invitation an invitation request works on changed while the request ran: their address moved, they
 * joined another organization, or they started to work in the organization. Nothing was written for them; asking again
 * works on the current state. Answered as 409 Conflict with the stable code {@link #CODE} in the same {@code {code,
 * message}} shape as the other coded errors.
 */
public class InvitationChangedException extends ClientErrorException {

    public static final String CODE = "INVITATION_CHANGED";

    public InvitationChangedException(String reason) {
        super(reason,
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "The invitation changed in the meantime. Please reload and try again."))
                        .build());
    }
}
