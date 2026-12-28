package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.api.dto.AdminReportDetail;
import app.hopps.chatbot.hoppler.report.api.dto.AdminReportItem;
import app.hopps.chatbot.hoppler.report.api.dto.AdminReportPage;
import app.hopps.chatbot.hoppler.report.api.dto.AdminReportSummary;
import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.report.domain.ReportStatusChange;
import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportFilter;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportStatusChangeRepository;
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
public class AdminReportService {

    private static final int COUNT_BATCH = 500;

    private final ReportRepository reports;
    private final ReportAttachmentRepository attachments;
    private final ReportStatusChangeRepository history;
    private final FileStorage storage;
    private final Clock clock = Clock.systemUTC();

    public AdminReportService(ReportRepository reports, ReportAttachmentRepository attachments,
            ReportStatusChangeRepository history, FileStorage storage) {
        this.reports = reports;
        this.attachments = attachments;
        this.history = history;
        this.storage = storage;
    }

    @Transactional
    public AdminReportPage list(ReportFilter filter, String sortField, boolean ascending, int page, int size) {
        List<Report> found = reports.find(filter, sortField, ascending, page * size, size);
        Map<UUID, Long> counts = attachments.countByReports(found.stream().map(Report::getId).toList());
        List<AdminReportItem> items = found.stream().map(report -> item(report, counts)).toList();
        return new AdminReportPage(items, page, size, reports.countMatching(filter));
    }

    @Transactional
    public AdminReportSummary summary(ReportFilter filter) {
        var cells = reports.countByTypeAndTopic(filter)
                .stream()
                .map(cell -> new AdminReportSummary.Cell(cell.type(), cell.topic(), cell.count()))
                .toList();
        Map<ReportStatus, Long> byStatus = reports.countByStatus(filter);
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new AdminReportSummary(cells, byStatus, total);
    }

    /**
     * @throws NotFoundException
     *             when no such report exists
     */
    @Transactional
    public AdminReportDetail detail(UUID id) {
        Report report = require(id);
        var files = attachments.listByReport(id)
                .stream()
                .map(a -> new AdminReportDetail.Attachment(a.getId(),
                        a.getContentType(), a.getSizeBytes(), a.getWidth(), a.getHeight()))
                .toList();
        var changes = history.listByReport(id)
                .stream()
                .map(c -> new AdminReportDetail.StatusChange(
                        c.getFromStatus(), c.getToStatus(), c.getChangedBy(), c.getChangedAt()))
                .toList();
        return new AdminReportDetail(report.getId(), report.getType(), report.getTopic(), report.getStatus(),
                report.getSource(), report.getTitle(), report.getDescription(), report.getReporterName(),
                report.getReporterOrgName(), report.getReporterOrgId(), report.getReporterEmail(),
                report.getClientMeta(), report.getConversationId() != null, report.getCreatedAt(),
                report.getUpdatedAt(), report.getDoneAt(), files, changes, report.getFaqEntryId(),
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
    public AdminReportDetail changeStatus(UUID id, ReportStatus status, String changedBy) {
        Report report = require(id);
        if (report.getStatus() != status) {
            var now = clock.instant();
            history.persist(new ReportStatusChange(id, report.getStatus(), status, changedBy, now));
            report.changeStatus(status, now);
            Log.infof("Report %s moved to %s by %s", id, status, changedBy);
        }
        return detail(id);
    }

    /**
     * Deletes the report with its screenshots and its history.
     *
     * @throws NotFoundException
     *             when no such report exists
     */
    @Transactional
    public void delete(UUID id, String deletedBy) {
        Report report = require(id);
        List<ReportAttachment> files = attachments.listByReport(id);
        history.deleteByReport(id);
        files.forEach(attachments::delete);
        reports.delete(report);
        reports.flush();
        files.forEach(file -> storage.delete(file.getStorageKey()));
        Log.infof("Report %s deleted by %s", id, deletedBy);
    }

    /**
     * Opens the image of a screenshot.
     *
     * @throws NotFoundException
     *             when the report or the screenshot does not exist, or the screenshot belongs to another report
     */
    public Image openAttachment(UUID reportId, UUID attachmentId) {
        ReportAttachment attachment = attachments.findById(attachmentId);
        if (attachment == null || !reportId.equals(attachment.getReportId())) {
            throw new NotFoundException();
        }
        return new Image(storage.get(attachment.getStorageKey()), attachment.getContentType());
    }

    /** An open screenshot; whoever receives it closes the file. */
    public record Image(StoredFile file, String contentType) {
    }

    /** All reports matching the filter as CSV. */
    @Transactional
    public String exportCsv(ReportFilter filter) {
        List<Report> found = reports.findAll(filter);
        Map<UUID, Long> counts = new HashMap<>();
        List<UUID> ids = new ArrayList<>(found.stream().map(Report::getId).toList());
        for (int from = 0; from < ids.size(); from += COUNT_BATCH) {
            counts.putAll(attachments.countByReports(ids.subList(from, Math.min(ids.size(), from + COUNT_BATCH))));
        }
        return ReportCsv.write(found, counts);
    }

    private Report require(UUID id) {
        Report report = reports.findById(id);
        if (report == null) {
            throw new NotFoundException();
        }
        return report;
    }

    private static AdminReportItem item(Report report, Map<UUID, Long> counts) {
        return new AdminReportItem(report.getId(), report.getType(), report.getTopic(), report.getStatus(),
                report.getSource(), report.getTitle(), report.getDescription(), report.getReporterName(),
                report.getReporterOrgName(), report.getReporterEmail(), counts.getOrDefault(report.getId(), 0L),
                report.getCreatedAt());
    }
}
