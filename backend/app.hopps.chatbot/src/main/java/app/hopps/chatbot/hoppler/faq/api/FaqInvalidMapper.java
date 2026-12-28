package app.hopps.chatbot.hoppler.faq.api;

import app.hopps.chatbot.hoppler.faq.api.dto.FaqProblemsResponse;
import app.hopps.chatbot.hoppler.faq.service.FaqInvalidException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Answers a rejected FAQ entry with 400 and the problems, so the editor can show them. */
@Provider
public class FaqInvalidMapper implements ExceptionMapper<FaqInvalidException> {

    @Override
    public Response toResponse(FaqInvalidException e) {
        return Response.status(Response.Status.BAD_REQUEST)
                .type(MediaType.APPLICATION_JSON)
                .entity(new FaqProblemsResponse(e.getMessage(), e.problems()))
                .build();
    }
}
