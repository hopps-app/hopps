package app.hopps.verband.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * A change that makes an association's preset mandatory while confirmed transactions in the organizations below have no
 * value for it, without the confirmation that they are reset to draft. Answered as 409 with the stable code
 * {@link #CODE} and the numbers to show.
 */
public class ReopenConfirmationRequiredException extends ClientErrorException {

    public static final String CODE = "REOPEN_CONFIRMATION_REQUIRED";

    public ReopenConfirmationRequiredException(long affectedCount, long organizationCount) {
        super("Confirmed transactions would be reset to draft",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message", "Confirmed transactions would be reset to draft",
                                "affectedCount", affectedCount, "organizationCount", organizationCount))
                        .build());
    }
}
