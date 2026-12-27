package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import jakarta.inject.Singleton;

/** Something went wrong with hopps or the team. Asks what it caused and what would be a good solution. */
@Singleton
public class ComplaintReport extends AbstractReportKind {

    public ComplaintReport(ReportDrafter drafter, ReportService reports) {
        super(ReportType.COMPLAINT, ReportFlow.fromResources("complaint", 2, true), drafter, reports);
    }
}
