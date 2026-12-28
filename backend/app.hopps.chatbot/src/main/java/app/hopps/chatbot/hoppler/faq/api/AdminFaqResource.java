package app.hopps.chatbot.hoppler.faq.api;

import app.hopps.chatbot.hoppler.faq.api.dto.FaqChangeResponse;
import app.hopps.chatbot.hoppler.faq.api.dto.FaqEntryRequest;
import app.hopps.chatbot.hoppler.faq.api.dto.FaqEntryResponse;
import app.hopps.chatbot.hoppler.faq.api.dto.FaqProblemsResponse;
import app.hopps.chatbot.hoppler.faq.api.dto.SimilarFaqResponse;
import app.hopps.chatbot.hoppler.faq.service.FaqService;
import app.hopps.chatbot.hoppler.faq.service.FaqSimilarity;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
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
import org.jboss.resteasy.reactive.ResponseStatus;

import java.util.List;
import java.util.UUID;
import java.util.Locale;

/** The FAQ of Hoppler for the hopps team, in the admin app. Only the realm role {@code admin} may call it. */
@Path("/admin/faq")
@Tag(name = "Hoppler admin FAQ")
@RolesAllowed(CallerIdentity.ADMIN_ROLE)
public class AdminFaqResource {

    private final SecurityIdentity identity;
    private final FaqService service;
    private final FaqSimilarity similarity;

    public AdminFaqResource(SecurityIdentity identity, FaqService service, FaqSimilarity similarity) {
        this.identity = identity;
        this.service = service;
        this.similarity = similarity;
    }

    @GET
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listFaq", summary = "List the FAQ entries", description = "Returns all entries by id, withdrawn ones included, optionally filtered. The text filter looks into the id, the question, the variants and the answers.")
    @APIResponse(responseCode = "200", description = "The entries", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqEntryResponse[].class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public List<FaqEntryResponse> list(
            @QueryParam("topic") @Parameter(description = "Only this topic") Topic topic,
            @QueryParam("active") @Parameter(description = "true for the active entries, false for the withdrawn ones") Boolean active,
            @QueryParam("q") @Parameter(description = "Text to look for") String q) {
        String needle = q == null || q.isBlank() ? null : q.strip().toLowerCase(Locale.ROOT);
        return service.list()
                .stream()
                .filter(stored -> active == null || stored.isActive() == active)
                .map(FaqMapper::response)
                .filter(entry -> topic == null || entry.topic() == topic)
                .filter(entry -> needle == null || matches(entry, needle))
                .toList();
    }

    @GET
    @Path("/similar")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "findSimilarFaq", summary = "Find entries that ask almost the same", description = "Compares the text with every question and variant of the active entries by meaning, with a local model, and returns the closest entries with their score, best first. Empty when the model is not installed or nothing is close enough.")
    @APIResponse(responseCode = "200", description = "The similar entries, at most five", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = SimilarFaqResponse[].class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public List<SimilarFaqResponse> similar(
            @QueryParam("q") @Parameter(description = "The text to compare, usually the question being typed") String q,
            @QueryParam("exclude") @Parameter(description = "Id of the entry being edited, which is left out") String exclude) {
        return similarity.find(q, exclude)
                .stream()
                .map(match -> new SimilarFaqResponse(match.id(), match.topic(), match.question(), match.phrase(),
                        Math.round(match.score() * 100) / 100.0))
                .toList();
    }

    @POST
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    @Operation(operationId = "createFaq", summary = "Create a FAQ entry", description = "Saves a new entry. Without an id the service makes a random one. The chat answers with it right after.")
    @APIResponse(responseCode = "201", description = "The entry is saved and the chat uses it", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqEntryResponse.class)))
    @APIResponse(responseCode = "400", description = "The entry breaks a rule: a field is missing, the id exists, the text holds something internal or the list of the router would be too long", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqProblemsResponse.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public FaqEntryResponse create(FaqEntryRequest request) {
        if (request == null || request.topic() == null) {
            throw new BadRequestException("topic is required");
        }
        String id = request.id() == null || request.id().isBlank() ? UUID.randomUUID().toString()
                : request.id().strip();
        return FaqMapper.response(service.create(FaqMapper.entry(request, id), caller()));
    }

    @PUT
    @Path("/{id}")
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "updateFaq", summary = "Change a FAQ entry", description = "Replaces the content of the entry. The id stays. The history keeps the entry before and after.")
    @APIResponse(responseCode = "200", description = "The changed entry", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqEntryResponse.class)))
    @APIResponse(responseCode = "400", description = "The entry breaks a rule", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqProblemsResponse.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The entry does not exist")
    public FaqEntryResponse update(@PathParam("id") @Parameter(description = "The entry") String id,
            FaqEntryRequest request) {
        if (request == null || request.topic() == null) {
            throw new BadRequestException("topic is required");
        }
        return FaqMapper.response(service.update(id, FaqMapper.entry(request, id), caller()));
    }

    @DELETE
    @Path("/{id}")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "withdrawFaq", summary = "Withdraw a FAQ entry", description = "Switches the entry off, so the chat no longer answers with it. It stays for the history and can be restored.")
    @APIResponse(responseCode = "200", description = "The withdrawn entry", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqEntryResponse.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The entry does not exist")
    public FaqEntryResponse withdraw(@PathParam("id") @Parameter(description = "The entry") String id) {
        return FaqMapper.response(service.withdraw(id, caller()));
    }

    @POST
    @Path("/{id}/restore")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "restoreFaq", summary = "Restore a withdrawn FAQ entry", description = "Switches the entry on again. It is checked like a new one.")
    @APIResponse(responseCode = "200", description = "The restored entry", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqEntryResponse.class)))
    @APIResponse(responseCode = "400", description = "The entry breaks a rule, for example the list of the router would be too long", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqProblemsResponse.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The entry does not exist")
    public FaqEntryResponse restore(@PathParam("id") @Parameter(description = "The entry") String id) {
        return FaqMapper.response(service.restore(id, caller()));
    }

    @GET
    @Path("/{id}/history")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getFaqHistory", summary = "Show the history of a FAQ entry", description = "Who changed the entry and when, newest first, with the entry before and after.")
    @APIResponse(responseCode = "200", description = "The history", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = FaqChangeResponse[].class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The entry does not exist")
    public List<FaqChangeResponse> history(@PathParam("id") @Parameter(description = "The entry") String id) {
        return service.history(id).stream().map(FaqMapper::change).toList();
    }

    private static boolean matches(FaqEntryResponse entry, String needle) {
        return entry.id().contains(needle) || entry.question().toLowerCase(Locale.ROOT).contains(needle)
                || entry.variants().stream().anyMatch(v -> v.toLowerCase(Locale.ROOT).contains(needle))
                || entry.answerDe().toLowerCase(Locale.ROOT).contains(needle)
                || (entry.answerEn() != null && entry.answerEn().toLowerCase(Locale.ROOT).contains(needle));
    }

    /** E-mail of the caller, for the history; the subject when the token has none. */
    private String caller() {
        CallerIdentity caller = CallerIdentity.from(identity);
        return caller.email() != null ? caller.email() : String.valueOf(caller.sub());
    }
}
