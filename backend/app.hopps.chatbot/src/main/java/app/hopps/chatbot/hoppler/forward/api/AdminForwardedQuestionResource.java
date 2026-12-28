package app.hopps.chatbot.hoppler.forward.api;

import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionCounts;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionDetail;
import app.hopps.chatbot.hoppler.forward.api.dto.AnswerQuestionRequest;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionPage;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionSummary;
import app.hopps.chatbot.hoppler.forward.api.dto.UpdateQuestionStatusRequest;
import app.hopps.chatbot.hoppler.forward.repository.ForwardedQuestionRepository;
import app.hopps.chatbot.hoppler.forward.service.AdminQuestionService;
import app.hopps.chatbot.hoppler.forward.service.AnswerService;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/** The questions for the hopps team, in the admin app. Only the realm role {@code admin} may call it. */
@Path("/admin/forwarded-questions")
@Tag(name = "Hoppler admin questions")
@RolesAllowed(CallerIdentity.ADMIN_ROLE)
public class AdminForwardedQuestionResource {

    private static final int SIZE_MAX = 100;

    private final SecurityIdentity identity;
    private final AdminQuestionService service;
    private final AnswerService answers;

    public AdminForwardedQuestionResource(SecurityIdentity identity, AdminQuestionService service,
            AnswerService answers) {
        this.identity = identity;
        this.service = service;
        this.answers = answers;
    }

    @GET
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listForwardedQuestions", summary = "List the questions", description = "Returns one page of the questions matching the filters, newest first unless sorted otherwise.")
    @APIResponse(responseCode = "200", description = "The page", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminQuestionPage.class)))
    @APIResponse(responseCode = "400", description = "The page, the size or the sort is not valid")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public AdminQuestionPage list(@BeanParam AdminQuestionQuery query,
            @QueryParam("page") @DefaultValue("0") @Parameter(description = "Index of the page, counted from 0") int page,
            @QueryParam("size") @DefaultValue("25") @Parameter(description = "Questions per page, 1 to 100") int size,
            @QueryParam("sort") @DefaultValue("createdAt,desc") @Parameter(description = "Field and direction, for example createdAt,desc. Fields: createdAt, topic, status, title, reporterOrgName") String sort) {
        if (page < 0 || size < 1 || size > SIZE_MAX) {
            throw new BadRequestException("page must be 0 or more and size 1 to " + SIZE_MAX);
        }
        String[] parts = sort.split(",");
        boolean ascending = parts.length == 2 && parts[1].equalsIgnoreCase("asc");
        boolean directionOk = parts.length == 1 || (parts.length == 2
                && (parts[1].equalsIgnoreCase("asc") || parts[1].equalsIgnoreCase("desc")));
        if (!directionOk || !ForwardedQuestionRepository.SORTABLE.contains(parts[0])) {
            throw new BadRequestException("Cannot sort by " + sort);
        }
        return service.list(query.toFilter(), parts[0], ascending, page, size);
    }

    @GET
    @Path("/summary")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "summarizeForwardedQuestions", summary = "Count the questions by topic", description = "Returns how many questions match the filters for each topic, and how many are in each status.")
    @APIResponse(responseCode = "200", description = "The counts", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminQuestionSummary.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public AdminQuestionSummary summary(@BeanParam AdminQuestionQuery query) {
        return service.summary(query.toFilter());
    }

    @GET
    @Path("/counts")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "countOpenForwardedQuestions", summary = "Count what waits for the team", description = "Returns how many questions nobody has opened yet and how many forwarded questions are not answered, for the badge of the menu.")
    @APIResponse(responseCode = "200", description = "The counts", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminQuestionCounts.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public AdminQuestionCounts counts() {
        return answers.counts();
    }

    @GET
    @Path("/export.csv")
    @Blocking
    @Produces("text/csv; charset=UTF-8")
    @Operation(operationId = "exportForwardedQuestions", summary = "Export the questions as CSV", description = "Returns all questions matching the filters as a CSV file for Excel: UTF-8 with a byte order mark, semicolon as delimiter.")
    @APIResponse(responseCode = "200", description = "The CSV file", content = @Content(mediaType = "text/csv", schema = @Schema(type = org.eclipse.microprofile.openapi.annotations.enums.SchemaType.STRING)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public Response export(@BeanParam AdminQuestionQuery query) {
        String csv = service.exportCsv(query.toFilter());
        String name = "hoppler-fragen-" + LocalDate.now(ZoneOffset.UTC) + ".csv";
        return Response.ok(csv)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .build();
    }

    @GET
    @Path("/{id}")
    @Blocking
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getForwardedQuestion", summary = "Show a question", description = "Returns the question with the contact data and the status history.")
    @APIResponse(responseCode = "200", description = "The question", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminQuestionDetail.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The question does not exist")
    public AdminQuestionDetail get(@PathParam("id") @Parameter(description = "The question") UUID id) {
        return service.detail(id);
    }

    @PATCH
    @Path("/{id}/status")
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "updateForwardedQuestionStatus", summary = "Change the status of a question", description = "Moves the question to the given status. Every move is allowed, also back to new. The history keeps who moved it.")
    @APIResponse(responseCode = "200", description = "The question with its new status", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminQuestionDetail.class)))
    @APIResponse(responseCode = "400", description = "The status is missing or unknown")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The question does not exist")
    public AdminQuestionDetail updateStatus(@PathParam("id") @Parameter(description = "The question") UUID id,
            UpdateQuestionStatusRequest request) {
        if (request == null || request.status() == null) {
            throw new BadRequestException("status is required");
        }
        return service.changeStatus(id, request.status(), caller());
    }

    @POST
    @Path("/{id}/answer")
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "answerForwardedQuestion", summary = "Answer a forwarded question", description = "Answers a question by an active FAQ entry (faqEntryId, the entry stays as it is) or by a text only for this question (text), exactly one of them. The question becomes done; who answered and when is kept and the status change is written to the history. A new FAQ entry or a new variant is written through the FAQ endpoints before.")
    @APIResponse(responseCode = "200", description = "The answered question", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AdminQuestionDetail.class)))
    @APIResponse(responseCode = "400", description = "Both or none of faqEntryId and text is given, the text is too long, the FAQ entry is withdrawn")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The question or the FAQ entry does not exist")
    @APIResponse(responseCode = "409", description = "The question is already answered (code ALREADY_ANSWERED)")
    public AdminQuestionDetail answer(@PathParam("id") @Parameter(description = "The question") UUID id,
            AnswerQuestionRequest request) {
        if (request == null) {
            throw new BadRequestException("faqEntryId or text is required");
        }
        return answers.answer(id, request.faqEntryId(), request.text(), caller());
    }

    @DELETE
    @Path("/{id}")
    @Blocking
    @ResponseStatus(204)
    @Operation(operationId = "deleteForwardedQuestion", summary = "Delete a question", description = "Deletes a question the team does not want, with its history.")
    @APIResponse(responseCode = "204", description = "The question is deleted")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    @APIResponse(responseCode = "404", description = "The question does not exist")
    public void delete(@PathParam("id") @Parameter(description = "The question") UUID id) {
        service.delete(id, caller());
    }

    /** E-mail of the caller, for the history and the log; the subject when the token has none. */
    private String caller() {
        CallerIdentity caller = CallerIdentity.from(identity);
        return caller.email() != null ? caller.email() : String.valueOf(caller.sub());
    }
}
