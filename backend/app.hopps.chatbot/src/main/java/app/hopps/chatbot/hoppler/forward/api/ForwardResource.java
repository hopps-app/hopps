package app.hopps.chatbot.hoppler.forward.api;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.domain.Message;
import app.hopps.chatbot.hoppler.conversation.domain.MessageRole;
import app.hopps.chatbot.hoppler.conversation.repository.MessageRepository;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.question.service.QuestionLogService;
import app.hopps.chatbot.hoppler.report.api.dto.ReportSubmittedResponse;
import app.hopps.chatbot.hoppler.report.kind.ReportContext;
import app.hopps.chatbot.hoppler.report.kind.ReportKinds;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.ratelimit.HopplerLimits;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import app.hopps.chatbot.hoppler.report.api.ReportContacts;

/**
 * Forwards the question Hoppler could not answer to the team. Open to everyone, like the chat. It sits outside the
 * token budget on purpose: it does not check it and does not count the call that rewords the question.
 */
@Path("/chat/conversations/{id}/forward")
@Tag(name = "Hoppler reports")
@PermitAll
public class ForwardResource {

    static final String NOTHING_TO_FORWARD = "NOTHING_TO_FORWARD";
    static final String ALREADY_FORWARDED = "ALREADY_FORWARDED";

    private final SecurityIdentity identity;
    private final ConversationService conversations;
    private final MessageRepository messages;
    private final QuestionLogService questionLog;
    private final ReportKinds kinds;
    private final ReportContacts contacts;
    private final HopplerLimits limits;

    public ForwardResource(SecurityIdentity identity, ConversationService conversations, MessageRepository messages,
            QuestionLogService questionLog, ReportKinds kinds, ReportContacts contacts, HopplerLimits limits) {
        this.identity = identity;
        this.conversations = conversations;
        this.messages = messages;
        this.questionLog = questionLog;
        this.kinds = kinds;
        this.contacts = contacts;
        this.limits = limits;
    }

    @POST
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "forwardQuestion", summary = "Forward the open question to the team", description = "Stores the question Hoppler could not answer as a report of type QUESTION: the question as typed is the description, its rewording by the model the title. If the model gives no usable text, the typed question is the title. Allowed only right after an answer of kind UNKNOWN, and once per question. A logged-in caller's contact comes from the token and the organization; a website visitor sends the conversation token as header X-Hoppler-Conversation and stays without contact. This call does not count against the daily token budget.")
    @APIResponse(responseCode = "201", description = "The question is with the team", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReportSubmittedResponse.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    @APIResponse(responseCode = "404", description = "The conversation does not exist or does not belong to the caller")
    @APIResponse(responseCode = "409", description = "The last answer is not an unknown one (code NOTHING_TO_FORWARD), or the question was already forwarded (code ALREADY_FORWARDED)")
    @APIResponse(responseCode = "429", description = "Too many reports from this address")
    public ReportSubmittedResponse forward(
            @PathParam("id") @Parameter(description = "The conversation") UUID id,
            @HeaderParam("X-Hoppler-Conversation") @Parameter(description = "Conversation token of an anonymous caller") String conversationToken,
            @Context HttpServerRequest http) {
        CallerIdentity caller = CallerIdentity.from(identity);
        Conversation conversation = conversations.requireOwned(id, caller, conversationToken);
        limits.checkReport(caller, http.remoteAddress().host());

        List<Message> last = messages.recent(conversation.getId(), 2);
        Message answer = last.size() == 2 ? last.get(1) : null;
        Message question = last.size() == 2 ? last.get(0) : null;
        if (answer == null || answer.getRole() != MessageRole.ASSISTANT || answer.getKind() != AnswerKind.UNKNOWN
                || question.getRole() != MessageRole.USER) {
            throw conflict(NOTHING_TO_FORWARD);
        }
        // Only the first forward of this answer passes; a row of the log that is gone cannot be marked
        if (answer.getQuestionLogId() != null && !questionLog.markForwarded(answer.getQuestionLogId())) {
            throw conflict(ALREADY_FORWARDED);
        }

        var kind = kinds.get(ReportType.QUESTION).orElseThrow();
        var context = new ReportContext(conversation.getId(), conversation.getChannel(), conversation.getLang(),
                question.getContent(), contacts.of(caller, conversation, null), List.of(), null);
        return new ReportSubmittedResponse(kind.submit(kind.draft(context), context).id());
    }

    private static WebApplicationException conflict(String code) {
        return new WebApplicationException(Response.status(Response.Status.CONFLICT)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("code", code))
                .build());
    }
}
