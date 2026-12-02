package app.hopps.verband.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The appointed person manages the association already. The only appointment answered differently from the others:
 * telling the appointing manager is harmless, since they see the person in the association's manager list anyway. A
 * person who only manages an association above it is appointed like anyone else, as that list does not show them.
 * Answered as 409 Conflict with the stable code {@link #CODE}.
 */
public class AlreadyManagerException extends ClientErrorException {

    public static final String CODE = "ALREADY_MANAGER";

    public AlreadyManagerException() {
        super("The person already manages the association",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "This email address already belongs to a manager of the association."))
                        .build());
    }
}
