package app.hopps.organization.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * The name of a member who works in the organization was to be corrected while there can be several organizations. The
 * name belongs to the person's account and shows in every organization they belong to, so only they change it, in their
 * profile; an admin of one organization must not rename them in all the others. Answered as 409 Conflict with the
 * stable code {@link #CODE} in the same {@code {code, message}} shape as the other coded errors.
 */
public class NameManagedByPersonException extends ClientErrorException {

    public static final String CODE = "NAME_MANAGED_BY_PERSON";

    public NameManagedByPersonException() {
        super("The name of an active member is changed by the member",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "The member changes their name themselves, in their profile."))
                        .build());
    }
}
