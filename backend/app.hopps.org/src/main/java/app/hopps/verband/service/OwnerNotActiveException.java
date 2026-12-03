package app.hopps.verband.service;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The member chosen as owner of an organization that leaves its association has not started to work there yet (their
 * invitation is pending, or could not be emailed). An organization without an association needs an owner who can act,
 * so only an active member can become it. Answered as 400 Bad Request with the stable code {@link #CODE}.
 */
public class OwnerNotActiveException extends BadRequestException {

    public static final String CODE = "OWNER_NOT_ACTIVE";

    public OwnerNotActiveException() {
        super("The new owner has not started to work in the organization yet",
                Response.status(Response.Status.BAD_REQUEST)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "Only a member who works in the organization already can become its owner."))
                        .build());
    }
}
