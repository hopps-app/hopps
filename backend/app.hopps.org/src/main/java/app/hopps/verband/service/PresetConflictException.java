package app.hopps.verband.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * A preset of an association that would clash with another one: a group name that is taken by a preset above or below,
 * also at the new place of a moved association ({@link #NAME_TAKEN}); a category that exists already in the preset for
 * another association in the hierarchy ({@link #VALUE_TAKEN}); or a top-level category that would get a parent while
 * associations below have added subcategories under it ({@link #SUBCATEGORIES_BELOW}). Answered as 409 with the code.
 */
public class PresetConflictException extends ClientErrorException {

    public static final String NAME_TAKEN = "PRESET_NAME_TAKEN";

    public static final String VALUE_TAKEN = "PRESET_VALUE_TAKEN";

    public static final String SUBCATEGORIES_BELOW = "PRESET_SUBCATEGORIES_BELOW";

    public PresetConflictException(String code, String message) {
        super(message,
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", code, "message", message))
                        .build());
    }
}
