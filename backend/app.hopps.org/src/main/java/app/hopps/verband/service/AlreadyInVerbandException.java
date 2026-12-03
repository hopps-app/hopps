package app.hopps.verband.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The organization to attach belongs to another association already; an organization belongs to at most one. Answered
 * as 409 Conflict with the stable code {@link #CODE}.
 */
public class AlreadyInVerbandException extends ClientErrorException {

    public static final String CODE = "ALREADY_IN_VERBAND";

    public AlreadyInVerbandException() {
        super("The organization belongs to another association",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "The organization belongs to another association. Detach it there first."))
                        .build());
    }
}
