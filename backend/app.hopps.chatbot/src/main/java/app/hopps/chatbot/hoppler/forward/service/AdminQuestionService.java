package app.hopps.chatbot.hoppler.forward.service;

import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionDetail;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionItem;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionPage;
import app.hopps.chatbot.hoppler.forward.api.dto.AdminQuestionSummary;
import app.hopps.chatbot.hoppler.forward.domain.ForwardedQuestion;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatusChange;
import app.hopps.chatbot.hoppler.forward.repository.QuestionFilter;
import app.hopps.chatbot.hoppler.forward.repository.ForwardedQuestionRepository;
import app.hopps.chatbot.hoppler.forward.repository.QuestionStatusChangeRepository;
import app.hopps.chatbot.hoppler.shared.storage.FileStorage;
import app.hopps.chatbot.hoppler.shared.storage.StoredFile;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What the hopps team does with the reports: look them up, move them through the statuses, delete, export. */
@ApplicationScoped
public class AdminQuestionService {

    private final ForwardedQuestionRepository reports;
    private final QuestionStatusChangeRepository history;
    private final Clock clock = Clock.systemUTC();

    public AdminQuestionService(ForwardedQuestionRepository reports, QuestionStatusChangeRepository history) {
        this.reports = reports;
        this.history = history;
    }

    @Transactional
    public AdminQuestionPage list(QuestionFilter filter, String sortField, boolean ascending, int page, int size) {
        List<ForwardedQuestion> found = reports.find(filter, sortField, ascending, page * size, size);
        List<AdminQuestionItem> items = found.stream().map(AdminQuestionService::item).toList();
        return new AdminQuestionPage(items, page, size, reports.countMatching(filter));
    }

    @Transactional
    public AdminQuestionSummary summary(QuestionFilter filter) {
        var cells = reports.countByTopic(filter)
                .entrySet()
                .stream()
                .map(cell -> new AdminQuestionSummary.Cell(cell.getKey(), cell.getValue()))
                .toList();
        Map<QuestionStatus, Long> byStatus = reports.countByStatus(filter);
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new AdminQuestionSummary(cells, byStatus, total);
    }

    /**
     * @throws NotFoundException
     *             when no such report exists
     */
    @Transactional
    public AdminQuestionDetail detail(UUID id) {
        ForwardedQuestion report = require(id);
        var changes = history.listByQuestion(id)
                .stream()
                .map(c -> new AdminQuestionDetail.StatusChange(
                        c.getFromStatus(), c.getToStatus(), c.getChangedBy(), c.getChangedAt()))
                .toList();
        return new AdminQuestionDetail(report.getId(), report.getTopic(), report.getStatus(),
                report.getSource(), report.getTitle(), report.getDescription(), report.getReporterName(),
                report.getReporterOrgName(), report.getReporterOrgId(), report.getReporterEmail(),
                report.getConversationId() != null, report.getCreatedAt(),
                report.getUpdatedAt(), report.getDoneAt(), changes, report.getFaqEntryId(),
                report.getAnswerText(),
                report.getAnsweredBy(), report.getAnsweredAt());
    }

    /**
     * Moves the report to {@code status}. Any move is allowed, also back to new. Moving to the status the report has
     * already changes nothing and writes no history.
     *
     * @param changedBy
     *            who moves it, for the history
     *
     * @throws NotFoundException
     *             when no such report exists
     */
    @Transactional
    public AdminQuestionDetail changeStatus(UUID id, QuestionStatus status, String changedBy) {
        ForwardedQuestion report = require(id);
        if (report.getStatus() != status) {
            var now = clock.instant();
            history.persist(new QuestionStatusChange(id, report.getStatus(), status, changedBy, now));
            report.changeStatus(status, now);
            Log.infof("ForwardedQuestion %s moved to %s by %s", id, status, changedBy);
        }
        return detail(id);
    }

    /**
     * Deletes the report with its history.
     *
     * @throws NotFoundException
     *             when no such report exists
     */
    @Transactional
    public void delete(UUID id, String deletedBy) {
        ForwardedQuestion report = require(id);
        history.deleteByQuestion(id);
        reports.delete(report);
        reports.flush();
        Log.infof("ForwardedQuestion %s deleted by %s", id, deletedBy);
    }

    /** All reports matching the filter as CSV. */
    @Transactional
    public String exportCsv(QuestionFilter filter) {
        List<ForwardedQuestion> found = reports.findAll(filter);
        return QuestionCsv.write(found);
    }

    private ForwardedQuestion require(UUID id) {
        ForwardedQuestion report = reports.findById(id);
        if (report == null) {
            throw new NotFoundException();
        }
        return report;
    }

    private static AdminQuestionItem item(ForwardedQuestion report) {
        return new AdminQuestionItem(report.getId(), report.getTopic(), report.getStatus(),
                report.getSource(), report.getTitle(), report.getDescription(), report.getReporterName(),
                report.getReporterOrgName(), report.getReporterEmail(), report.getCreatedAt());
    }
}
