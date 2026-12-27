package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import jakarta.inject.Singleton;

/**
 * Something hopps should be able to do. Asks for the goal, who needs it and the workaround; a screenshot is often a
 * mockup.
 */
@Singleton
public class FeatureReport extends AbstractReportKind {

    public FeatureReport(ReportDrafter drafter, ReportService reports) {
        super(ReportType.FEATURE, ReportFlow.fromResources("feature", 3, true), drafter, reports);
    }
}
