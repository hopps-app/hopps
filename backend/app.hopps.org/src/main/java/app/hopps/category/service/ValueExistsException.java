package app.hopps.category.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * A category with that name already exists in the group. Answered as 409 Conflict with the stable code {@link #CODE}.
 */
public class ValueExistsException extends ClientErrorException {

    public static final String CODE = "VALUE_EXISTS";

    public ValueExistsException(String name) {
        super("The group already has a category named " + name,
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message", "The group already has a category named " + name))
                        .build());
    }
}
