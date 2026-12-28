package app.hopps.chatbot.hoppler.conversation.api;

import app.hopps.chatbot.hoppler.conversation.api.dto.ChatContextResponse;
import app.hopps.chatbot.hoppler.conversation.api.dto.ConversationResponse;
import app.hopps.chatbot.hoppler.conversation.api.dto.StartConversationRequest;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.conversation.service.ConversationTokens;
import app.hopps.chatbot.hoppler.report.kind.ReportKind;
import app.hopps.chatbot.hoppler.report.kind.ReportKinds;
import app.hopps.chatbot.hoppler.shared.budget.LlmHealth;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.org.OrgUserGateway;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Chat with Hoppler, the AI assistant. Open to everyone: a logged-in caller (bearer token) is recognized by its token,
 * an anonymous website visitor by the conversation token this API hands out.
 */
@Path("/chat")
@Tag(name = "Hoppler chat")
@PermitAll
public class ChatResource {

    static final String DEFAULT_LANG = "de";
    static final Set<String> LANGUAGES = Set.of("de", "en", "uk");

    private final SecurityIdentity identity;
    private final OrgUserGateway org;
    private final ConversationService conversations;
    private final ConversationTokens tokens;
    private final ReportKinds reportKinds;
    private final LlmHealth llm;

    public ChatResource(SecurityIdentity identity, OrgUserGateway org, ConversationService conversations,
            ConversationTokens tokens, ReportKinds reportKinds, LlmHealth llm) {
        this.identity = identity;
        this.org = org;
        this.conversations = conversations;
        this.tokens = tokens;
        this.reportKinds = reportKinds;
        this.llm = llm;
    }

    @GET
    @Path("/context")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getChatContext", summary = "Who is chatting", description = "Returns what Hoppler knows about the caller, for the greeting: whether the caller is logged in, their name and their organization. Without a token the caller is anonymous.")
    @APIResponse(responseCode = "200", description = "Context of the caller", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ChatContextResponse.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    public ChatContextResponse getContext() {
        CallerIdentity caller = CallerIdentity.from(identity);
        if (!caller.isAuthenticated()) {
            return new ChatContextResponse(true, null, null, tiles(), llm.isAvailable());
        }
        return new ChatContextResponse(false, firstName(caller.name()),
                organizationOf(caller).map(UserOrganization::name).orElse(null), tiles(), llm.isAvailable());
    }

    @POST
    @Path("/conversations")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "startConversation", summary = "Start a conversation", description = "Starts a conversation with Hoppler. Anonymous callers get a conversationToken that has to accompany every later call as header X-Hoppler-Conversation. Logged-in callers are bound to the conversation by their token.")
    @APIResponse(responseCode = "201", description = "Conversation started", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ConversationResponse.class)))
    @APIResponse(responseCode = "400", description = "Channel missing or language not supported")
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller's organization has switched Hoppler off (code HOPPLER_DISABLED)")
    public ConversationResponse startConversation(StartConversationRequest request) {
        if (request == null || request.channel() == null) {
            throw new BadRequestException("channel is required");
        }
        String lang = request.lang() == null || request.lang().isBlank() ? DEFAULT_LANG : request.lang();
        if (!LANGUAGES.contains(lang)) {
            throw new BadRequestException(
                    "lang must be one of " + String.join(", ", new java.util.TreeSet<>(LANGUAGES)));
        }

        CallerIdentity caller = CallerIdentity.from(identity);
        Optional<UserOrganization> organization = organizationOf(caller);
        if (organization.isPresent() && !organization.get().offersHoppler()) {
            throw new ForbiddenException(Response.status(Response.Status.FORBIDDEN)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("code", "HOPPLER_DISABLED"))
                    .build());
        }
        Conversation conversation = conversations.start(request.channel(), lang, caller, organization);
        String token = caller.isAuthenticated() ? null : tokens.sign(conversation.getId());
        return new ConversationResponse(conversation.getId(), token);
    }

    /**
     * A tile for every kind the person starts themselves. A question is forwarded from an answer, so it has no tile.
     */
    private List<ReportType> tiles() {
        return reportKinds.all().stream().map(ReportKind::type).filter(type -> type != ReportType.QUESTION).toList();
    }

    private Optional<UserOrganization> organizationOf(CallerIdentity caller) {
        return caller.isAuthenticated() ? org.findMyOrganization() : Optional.empty();
    }

    /** The greeting uses the first name only. An e-mail address is never shown, so without a name there is none. */
    private static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        return fullName.trim().split("\\s+")[0];
    }
}
