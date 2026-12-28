package app.hopps.chatbot.hoppler.forward.service;

import app.hopps.chatbot.hoppler.faq.repository.StoredFaqRepository;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionCounts;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionDetail;
import app.hopps.chatbot.hoppler.forward.domain.ForwardedQuestion;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatusChange;
import app.hopps.chatbot.hoppler.forward.repository.ForwardedQuestionRepository;
import app.hopps.chatbot.hoppler.forward.repository.QuestionStatusChangeRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

/**
 * The team answers a forwarded question. The answer is a FAQ entry (no copy of its text) or a text only for this
 * question; the report is done, who did it and when are kept, and the status change is written to the history, all in
 * one transaction. A FAQ entry for the answer is written through the FAQ service before, not here.
 */
@ApplicationScoped
public class AnswerService {

    static final int TEXT_MAX = 5000;
    public static final String ALREADY_ANSWERED = "ALREADY_ANSWERED";

    private final ForwardedQuestionRepository reports;
    private final QuestionStatusChangeRepository history;
    private final StoredFaqRepository entries;
    private final AdminQuestionService details;
    private final Clock clock = Clock.systemUTC();

    public AnswerService(ForwardedQuestionRepository reports, QuestionStatusChangeRepository history,
            StoredFaqRepository entries, AdminQuestionService details) {
        this.reports = reports;
        this.history = history;
        this.entries = entries;
        this.details = details;
    }

    /**
     * @param faqEntryId
     *            the active FAQ entry that answers it, or {@code null}
     * @param text
     *            the answer only for this question, or {@code null}; exactly one of the two is given
     * @param by
     *            who answers, for the history
     *
     * @throws NotFoundException
     *             when the report or the FAQ entry does not exist
     * @throws BadRequestException
     *             when both or none is given, the text is too long, the entry is withdrawn or the report is no question
     * @throws WebApplicationException
     *             409 with the code {@value #ALREADY_ANSWERED} when the question is answered
     */
    @Transactional
    public AdminQuestionDetail answer(UUID questionId, String faqEntryId, String text, String by) {
        boolean byEntry = faqEntryId != null && !faqEntryId.isBlank();
        boolean byText = text != null && !text.isBlank();
        if (byEntry == byText) {
            throw new BadRequestException("Give either faqEntryId or text");
        }
        if (byText && text.strip().length() > TEXT_MAX) {
            throw new BadRequestException("The text has at most " + TEXT_MAX + " characters");
        }
        ForwardedQuestion report = reports.findById(questionId);
        if (report == null) {
            throw new NotFoundException();
        }
        if (report.getAnsweredAt() != null) {
            throw new WebApplicationException(Response.status(Response.Status.CONFLICT)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("code", ALREADY_ANSWERED))
                    .build());
        }
        if (byEntry) {
            var entry = entries.findById(faqEntryId.strip());
            if (entry == null) {
                throw new NotFoundException();
            }
            if (!entry.isActive()) {
                throw new BadRequestException("The FAQ entry is withdrawn");
            }
        }

        var now = clock.instant();
        history.persist(new QuestionStatusChange(questionId, report.getStatus(), QuestionStatus.DONE, by, now));
        report.answer(byEntry ? faqEntryId.strip() : null, byText ? text.strip() : null, by, now);
        report.changeStatus(QuestionStatus.DONE, now);
        Log.infof("Question %s answered by %s", questionId, by);
        return details.detail(questionId);
    }

    @Transactional
    public AdminQuestionCounts counts() {
        return new AdminQuestionCounts(reports.countNew(), reports.countOpenQuestions());
    }
}
