package app.hopps.chatbot.hoppler.conversation.api;

import app.hopps.chatbot.hoppler.conversation.api.dto.MessageDoneResponse;
import app.hopps.chatbot.hoppler.conversation.api.dto.ReportDraftResponse;
import app.hopps.chatbot.hoppler.conversation.api.dto.SendMessageRequest;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.service.ChatEvent;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.conversation.service.HopplerChatService;
import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.UUID;

/**
 * Sends a message to Hoppler and streams the answer as server-sent events: the text in default events, then one
 * {@code done} event with a JSON body.
 */
@Path("/chat/conversations/{id}/messages")
@Tag(name = "Hoppler chat")
@PermitAll
public class MessageResource {

    static final String CONVERSATION_HEADER = "X-Hoppler-Conversation";

    private final SecurityIdentity identity;
    private final ConversationService conversations;
    private final HopplerChatService chat;
    private final ObjectMapper mapper;

    public MessageResource(SecurityIdentity identity, ConversationService conversations, HopplerChatService chat,
            ObjectMapper mapper) {
        this.identity = identity;
        this.conversations = conversations;
        this.chat = chat;
        this.mapper = mapper;
    }

    @POST
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @Operation(operationId = "sendMessage", summary = "Send a message", description = "Sends a message to Hoppler and streams the answer as text/event-stream: the text in default events, then an event named done with the kind of the answer. Anonymous callers send their conversation token as header X-Hoppler-Conversation.")
    @APIResponse(responseCode = "200", description = "The answer as a stream of events")
    @APIResponse(responseCode = "400", description = "The text is missing or too long, or the mode has no report kind")
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    @APIResponse(responseCode = "404", description = "The conversation does not exist or does not belong to the caller")
    @APIResponse(responseCode = "429", description = "Too many messages, or the conversation is full")
    @APIResponse(responseCode = "503", description = "The daily budget is used up or the language model is not available (body code HOPPLER_BUDGET_EXHAUSTED or HOPPLER_LLM_UNAVAILABLE)")
    public Multi<OutboundSseEvent> sendMessage(
            @PathParam("id") @Parameter(description = "The conversation") UUID id,
            @HeaderParam(CONVERSATION_HEADER) @Parameter(description = "Conversation token of an anonymous caller") String conversationToken,
            SendMessageRequest request, @Context Sse sse, @Context HttpServerRequest http) {
        if (request == null) {
            throw new BadRequestException("text is required");
        }
        CallerIdentity caller = CallerIdentity.from(identity);
        Conversation conversation = conversations.requireOwned(id, caller, conversationToken);
        MessageMode mode = request.mode() == null ? MessageMode.ASK : request.mode();

        return chat.answer(conversation, caller, http.remoteAddress().host(), request.text(), mode)
                .map(event -> toSse(sse, event));
    }

    /**
     * Turns a chat event into a server-sent event. Text becomes an unnamed event with the chunk as data. The end of the
     * answer becomes the event {@code done}, whose data is the JSON of a {@link MessageDoneResponse}: the answer kind
     * and, depending on it, the choices, the report draft or the kind of report to suggest.
     */
    private OutboundSseEvent toSse(Sse sse, ChatEvent event) {
        return switch (event) {
            case ChatEvent.Text text -> sse.newEvent(spaced(text.text()));
            case ChatEvent.Done done -> sse.newEventBuilder()
                    .name("done")
                    .data(String.class, json(new MessageDoneResponse(done.kind(), done.faqId(), done.choices(),
                            done.draft() == null ? null : ReportDraftResponse.of(done.draft()), done.suggest())))
                    .build();
        };
    }

    /**
     * Puts a space after every {@code data:}. Clients drop one leading space of each data line, so without it a chunk
     * like " world" would arrive as "world" and words would stick together.
     */
    private static String spaced(String text) {
        return " " + text.replace("\n", "\n ");
    }

    private String json(MessageDoneResponse done) {
        try {
            return mapper.writeValueAsString(done);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
