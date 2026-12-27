package app.hopps.verband.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The manager to be removed, or leaving, is the last person who manages the association, directly or through an
 * association above it. An association always keeps a manager; only the platform admin may remove the last one.
 * Answered as 409 Conflict with the stable code {@link #CODE}.
 */
public class LastManagerException extends ClientErrorException {

    public static final String CODE = "LAST_MANAGER";

    public LastManagerException() {
        super("The last manager of an association cannot be removed",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "The association's last manager stays. Appoint another manager first."))
                        .build());
    }
}
