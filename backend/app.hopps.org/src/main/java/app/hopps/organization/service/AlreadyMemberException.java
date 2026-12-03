package app.hopps.organization.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The invited person already belongs to the organization. The only invitation that is answered differently from the
 * others: telling the inviting admin is harmless here, since they can see the person in their own member list anyway.
 * Answered as 409 Conflict with the stable code {@link #CODE} in the same {@code {code, message}} shape as the other
 * coded errors.
 */
public class AlreadyMemberException extends ClientErrorException {

    public static final String CODE = "ALREADY_MEMBER";

    public AlreadyMemberException() {
        super("The person is already a member of the organization",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "This email address already belongs to a member of the organization."))
                        .build());
    }
}
