package app.hopps.report.service;

import app.hopps.report.api.dto.MyReportDetail;
import app.hopps.report.api.dto.MyReportItem;
import app.hopps.report.domain.Report;
import app.hopps.report.repository.ReportRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;

import java.util.List;
import java.util.UUID;

/** The reports a logged-in person sent. */
@ApplicationScoped
public class MyReportService {

    /** The most reports the list holds, newest first. */
    static final int LIST_SIZE = 50;

    /** The characters of the description the list shows. */
    static final int EXCERPT_CHARS = 160;

    private final ReportRepository reports;

    public MyReportService(ReportRepository reports) {
        this.reports = reports;
    }

    @Transactional
    public List<MyReportItem> list(String userSub) {
        return reports.findByUser(userSub, LIST_SIZE).stream().map(MyReportService::item).toList();
    }

    /**
     * @throws NotFoundException
     *             when there is no such report or it belongs to someone else, so ids of others are not confirmed
     */
    @Transactional
    public MyReportDetail get(String userSub, UUID id) {
        Report report = reports.findById(id);
        if (report == null || report.getUserSub() == null || !report.getUserSub().equals(userSub)) {
            throw new NotFoundException();
        }
        return new MyReportDetail(report.getId(), report.getType(), report.getTopic(), report.getStatus(),
                report.getTitle(), report.getDescription(), report.getCreatedAt(), report.getUpdatedAt(),
                report.getDoneAt());
    }

    private static MyReportItem item(Report report) {
        return new MyReportItem(report.getId(), report.getType(), report.getTopic(), report.getStatus(),
                report.getTitle(), excerpt(report.getDescription()), report.getCreatedAt(), report.getUpdatedAt());
    }

    /** The first characters of the text with its line breaks and runs of blanks folded into single blanks. */
    static String excerpt(String text) {
        String flat = text == null ? "" : text.strip().replaceAll("\\s+", " ");
        return flat.length() <= EXCERPT_CHARS ? flat : flat.substring(0, EXCERPT_CHARS).stripTrailing() + "…";
    }
}
