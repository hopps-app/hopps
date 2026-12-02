package app.hopps.organization.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The organization's last owner was to be demoted, removed or to leave. An organization always keeps an owner, so
 * another member has to be made one first. Answered as 409 Conflict with the stable code {@link #CODE} in the same
 * {@code {code, message}} shape as the other coded errors.
 */
public class LastOwnerException extends ClientErrorException {

    public static final String CODE = "LAST_OWNER";

    public LastOwnerException() {
        super("The last owner cannot be demoted or removed",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "The organization's last owner stays. Make another member an owner first."))
                        .build());
    }
}
