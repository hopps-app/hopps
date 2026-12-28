package app.hopps.chatbot.hoppler.forward.api;

import app.hopps.chatbot.hoppler.forward.api.dto.MyQuestionDetail;
import app.hopps.chatbot.hoppler.forward.api.dto.MyQuestionItem;
import app.hopps.chatbot.hoppler.forward.service.MyQuestionService;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;
import java.util.UUID;

/**
 * "My questions": what a logged-in person sent to the team and what the team answered. Only the caller's own questions,
 * found by the account that sent them; an anonymous visitor has no list.
 */
@Path("/chat/questions/mine")
@Tag(name = "Hoppler questions")
@Authenticated
public class MyQuestionResource {

    private final SecurityIdentity identity;
    private final MyQuestionService questions;

    public MyQuestionResource(SecurityIdentity identity, MyQuestionService questions) {
        this.identity = identity;
        this.questions = questions;
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listMyQuestions", summary = "List the questions of the caller", description = "Returns the questions the logged-in caller sent, newest first, at most 50.")
    @APIResponse(responseCode = "200", description = "The questions", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyQuestionItem[].class)))
    @APIResponse(responseCode = "401", description = "Not logged in")
    public List<MyQuestionItem> list() {
        return questions.list(CallerIdentity.from(identity).sub());
    }

    @GET
    @Path("/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getMyQuestion", summary = "Show a question of the caller", description = "Returns the question with the answer of the team when it is a question that was answered.")
    @APIResponse(responseCode = "200", description = "The question", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = MyQuestionDetail.class)))
    @APIResponse(responseCode = "401", description = "Not logged in")
    @APIResponse(responseCode = "404", description = "There is no such question, or it belongs to someone else")
    public MyQuestionDetail get(@PathParam("id") @Parameter(description = "The question") UUID id,
            @QueryParam("lang") @Parameter(description = "Language of the answer: de or en, default de") String lang) {
        return questions.get(CallerIdentity.from(identity).sub(), id, "en".equalsIgnoreCase(lang) ? "en" : "de");
    }
}
