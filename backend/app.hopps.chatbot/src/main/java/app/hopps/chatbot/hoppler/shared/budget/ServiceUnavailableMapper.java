package app.hopps.chatbot.hoppler.shared.budget;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ServiceUnavailableException;

import java.util.Map;

/** Gives the two 503 answers of Hoppler a JSON body with a {@code code}, which the widget reads. */
@Provider
public class ServiceUnavailableMapper implements ExceptionMapper<ServiceUnavailableException> {

    @Override
    public Response toResponse(ServiceUnavailableException e) {
        if (e instanceof BudgetExhaustedException || e instanceof LlmUnavailableException) {
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("code", e.getMessage()))
                    .build();
        }
        return e.getResponse();
    }
}
