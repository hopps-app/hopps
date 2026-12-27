package app.hopps.chatbot.hoppler.question.api;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.question.api.dto.QuestionEntry;
import app.hopps.chatbot.hoppler.question.api.dto.QuestionStats;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import io.smallrye.common.annotation.Blocking;
import jakarta.annotation.security.RolesAllowed;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * What people ask Hoppler, for the hopps team in the admin app: which topics come up and which questions stayed
 * unanswered. The log has no link to a person or a conversation. Only the realm role {@code admin} may call it.
 */
@Path("/admin/questions")
@Tag(name = "Hoppler admin questions")
@RolesAllowed(CallerIdentity.ADMIN_ROLE)
public class AdminQuestionResource {

    private static final int SIZE_MAX = 100;

    private final QuestionLogRepository log;

    public AdminQuestionResource(QuestionLogRepository log) {
        this.log = log;
    }

    @GET
    @Path("/stats")
    @Blocking
    @Transactional
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "getQuestionStats", summary = "Count the questions by topic", description = "Returns for each topic how many questions were asked and how many of them Hoppler could not answer. The topic with the most questions comes first.")
    @APIResponse(responseCode = "200", description = "The counts", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = QuestionStats.class)))
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public QuestionStats stats(
            @QueryParam("from") @Parameter(description = "Only questions asked on or after this day (UTC)") LocalDate from,
            @QueryParam("to") @Parameter(description = "Only questions asked on or before this day (UTC)") LocalDate to) {
        var topics = log.countByTopic(start(from), end(to))
                .stream()
                .map(count -> new QuestionStats.TopicStats(
                        count.topic(), count.questions(), count.unanswered(), count.forwarded()))
                .toList();
        return new QuestionStats(topics);
    }

    @GET
    @Blocking
    @Transactional
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(operationId = "listQuestions", summary = "List the questions", description = "Returns one page of the question log, newest first. With kind=UNKNOWN it lists the questions that stayed open.")
    @APIResponse(responseCode = "200", description = "The page", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = QuestionEntry.Page.class)))
    @APIResponse(responseCode = "400", description = "The page or the size is not valid")
    @APIResponse(responseCode = "401", description = "The bearer token is missing, invalid or expired")
    @APIResponse(responseCode = "403", description = "The caller does not have the role admin")
    public QuestionEntry.Page list(
            @QueryParam("kind") @Parameter(description = "Only questions answered this way, for example UNKNOWN") AnswerKind kind,
            @QueryParam("topic") @Parameter(description = "Only questions about this topic") Topic topic,
            @QueryParam("from") @Parameter(description = "Only questions asked on or after this day (UTC)") LocalDate from,
            @QueryParam("to") @Parameter(description = "Only questions asked on or before this day (UTC)") LocalDate to,
            @QueryParam("page") @DefaultValue("0") @Parameter(description = "Index of the page, counted from 0") int page,
            @QueryParam("size") @DefaultValue("25") @Parameter(description = "Questions per page, 1 to 100") int size) {
        if (page < 0 || size < 1 || size > SIZE_MAX) {
            throw new BadRequestException("page must be 0 or more and size 1 to " + SIZE_MAX);
        }
        Instant start = start(from);
        Instant end = end(to);
        var items = log.find(kind, topic, start, end, page * size, size)
                .stream()
                .map(e -> new QuestionEntry(e.getId(), e.getChannel(), e.getTopic(), e.getKind(), e.getFaqId(),
                        e.getSummary(), e.isForwarded(), e.getCreatedAt()))
                .toList();
        return new QuestionEntry.Page(items, page, size, log.countMatching(kind, topic, start, end));
    }

    private static Instant start(LocalDate day) {
        return day == null ? null : day.atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    private static Instant end(LocalDate day) {
        return day == null ? null : day.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }
}
