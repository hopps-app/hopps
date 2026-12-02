package app.hopps.verband.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * A preset of an association that would clash with another one: a group name that is taken by a preset above or below
 * ({@link #NAME_TAKEN}), or a category another sub-association has added already ({@link #VALUE_TAKEN}). Answered as
 * 409 with the code.
 */
public class PresetConflictException extends ClientErrorException {

    public static final String NAME_TAKEN = "PRESET_NAME_TAKEN";

    public static final String VALUE_TAKEN = "PRESET_VALUE_TAKEN";

    public PresetConflictException(String code, String message) {
        super(message,
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", code, "message", message))
                        .build());
    }
}
