package app.hopps.category.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * A change to what is preset in a category group by someone who did not preset it: deleting, moving or changing a
 * preset value, or renaming, re-scoping or deleting a preset group. Answered as 409 Conflict with the stable code
 * {@link #CODE} in the same {@code {code, message}} shape as the other coded errors.
 */
public class PresetLockedException extends ClientErrorException {

    public static final String CODE = "PRESET_LOCKED";

    public PresetLockedException(String message) {
        super(message,
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message", message))
                        .build());
    }
}
