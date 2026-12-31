package app.hopps.category.service;

import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/**
 * Renaming a category that confirmed transactions carry: they store the name as text and cannot be changed without
 * reopening them. Answered as 409 Conflict with the stable code {@link #CODE}, in the same {@code {code, message}}
 * shape as the other coded errors.
 */
public class ValueInConfirmedBookingsException extends ClientErrorException {

    public static final String CODE = "VALUE_IN_CONFIRMED_BOOKINGS";

    public ValueInConfirmedBookingsException(long confirmed) {
        super("The category is used by " + confirmed + " confirmed transactions, reopen them to rename it",
                Response.status(Response.Status.CONFLICT)
                        .type(MediaType.APPLICATION_JSON)
                        .entity(Map.of("code", CODE, "message",
                                "The category is used by " + confirmed
                                        + " confirmed transactions, reopen them to rename it"))
                        .build());
    }
}
