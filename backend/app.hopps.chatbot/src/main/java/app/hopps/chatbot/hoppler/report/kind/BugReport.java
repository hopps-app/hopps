package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import jakarta.inject.Singleton;

/** Something does not work as expected. Asks what happened, how often and for the error message; screenshots help. */
@Singleton
public class BugReport extends AbstractReportKind {

    public BugReport(ReportDrafter drafter, ReportService reports) {
        super(ReportType.BUG, ReportFlow.fromResources("bug", 3, true), drafter, reports);
    }
}
