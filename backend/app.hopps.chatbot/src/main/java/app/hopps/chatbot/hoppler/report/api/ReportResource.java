package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.api.dto.ReportContactRequest;
import app.hopps.chatbot.hoppler.report.api.dto.ReportSubmittedResponse;
import app.hopps.chatbot.hoppler.report.api.dto.SubmitReportRequest;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.kind.ReportContact;
import app.hopps.chatbot.hoppler.report.kind.ReportContext;
import app.hopps.chatbot.hoppler.report.kind.ReportDraft;
import app.hopps.chatbot.hoppler.report.kind.ReportKinds;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.org.OrgUserGateway;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.ratelimit.HopplerLimits;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.security.identity.SecurityIdentity;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Sends a report to the hopps team. Open to everyone, like the chat: a logged-in caller is recognized by the token, a
 * website visitor by the conversation token.
 */
@Path("/chat/reports")
@Tag(name = "Hoppler reports")
@PermitAll
public class ReportResource {

    private final SecurityIdentity identity;
    private final OrgUserGateway org;
    private final ConversationService conversations;
    private final ReportKinds kinds;
    private final HopplerLimits limits;
    private final ObjectMapper mapper;

    public ReportResource(SecurityIdentity identity, OrgUserGateway org, ConversationService conversations,
            ReportKinds kinds, HopplerLimits limits, ObjectMapper mapper) {
        this.identity = identity;
        this.org = org;
        this.conversations = conversations;
        this.kinds = kinds;
        this.limits = limits;
        this.mapper = mapper;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "submitReport", summary = "Send a report to the team", description = "Stores the draft the person confirmed, or the plain form. A logged-in caller's contact comes from the token and the organization, a website visitor's from the contact in the body. With a conversationId the caller has to own the conversation; anonymous callers send the conversation token as header X-Hoppler-Conversation. A filled honeypot answers 201 without storing anything.")
    @APIResponse(responseCode = "201", description = "The report is stored", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReportSubmittedResponse.class)))
    @APIResponse(responseCode = "400", description = "The kind is unknown or a limit is broken: title, description, e-mail address or screenshots")
    @APIResponse(responseCode = "401", description = "The bearer token is invalid or expired")
    @APIResponse(responseCode = "404", description = "The conversation does not exist or does not belong to the caller")
    @APIResponse(responseCode = "429", description = "Too many reports from this address")
    public ReportSubmittedResponse submitReport(
            @HeaderParam("X-Hoppler-Conversation") @Parameter(description = "Conversation token of an anonymous caller") String conversationToken,
            SubmitReportRequest request, @Context HttpServerRequest http) {
        if (request == null || request.type() == null || request.topic() == null) {
            throw new BadRequestException("type and topic are required");
        }
        if (request.honeypot() != null && !request.honeypot().isBlank()) {
            return new ReportSubmittedResponse(UUID.randomUUID());
        }
        List<UUID> attachments = request.attachmentIds() == null ? List.of() : request.attachmentIds();
        if (!attachments.isEmpty()) {
            throw new BadRequestException("Screenshots are not available yet");
        }
        var kind = kinds.get(request.type())
                .orElseThrow(() -> new BadRequestException("Reports of type " + request.type() + " are not available"));

        CallerIdentity caller = CallerIdentity.from(identity);
        limits.checkReport(caller, http.remoteAddress().host());
        Conversation conversation = request.conversationId() == null ? null
                : conversations.requireOwned(request.conversationId(), caller, conversationToken);

        var draft = new ReportDraft(request.type(), request.topic(), request.title(), request.description(),
                attachments);
        var context = new ReportContext(conversation == null ? null : conversation.getId(),
                conversation == null ? ConversationChannel.WEBSITE : conversation.getChannel(),
                conversation == null ? null : conversation.getLang(), "", contact(caller, conversation, request),
                attachments, clientMeta(request));
        return new ReportSubmittedResponse(kind.submit(draft, context).id());
    }

    /** Logged in: from the token and the organization. Website: what the person gave, or nothing. */
    private ReportContact contact(CallerIdentity caller, Conversation conversation, SubmitReportRequest request) {
        if (caller.isAuthenticated()) {
            Optional<UserOrganization> organization = conversation != null && conversation.getOrgId() != null
                    ? Optional.of(new UserOrganization(conversation.getOrgId(), conversation.getOrgName()))
                    : org.findMyOrganization();
            return new ReportContact(ReportSource.LOGIN, caller.name(), caller.email(),
                    organization.map(UserOrganization::name).orElse(null),
                    organization.map(UserOrganization::id).orElse(null), caller.sub());
        }
        ReportContactRequest given = request.contact();
        return given == null ? ReportContact.anonymousWebsite()
                : new ReportContact(ReportSource.WEBSITE, given.name(), given.email(), given.organization(), null,
                        null);
    }

    private String clientMeta(SubmitReportRequest request) {
        if (request.clientMeta() == null || request.clientMeta().isEmpty()) {
            return null;
        }
        try {
            return mapper.writeValueAsString(request.clientMeta());
        } catch (JsonProcessingException e) {
            throw new BadRequestException("clientMeta is not valid");
        }
    }
}
