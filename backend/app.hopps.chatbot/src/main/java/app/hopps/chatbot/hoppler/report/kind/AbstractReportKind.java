package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;

/**
 * The steps all kinds share. A kind only declares its type and its flow; what differs in the questions and in the draft
 * is the text of its prompt files.
 */
public abstract class AbstractReportKind implements ReportKind {

    private final ReportType type;
    private final ReportFlow flow;
    private final ReportDrafter drafter;
    private final ReportService reports;

    protected AbstractReportKind(ReportType type, ReportFlow flow, ReportDrafter drafter, ReportService reports) {
        this.type = type;
        this.flow = flow;
        this.drafter = drafter;
        this.reports = reports;
    }

    @Override
    public ReportType type() {
        return type;
    }

    @Override
    public ReportFlow flow() {
        return flow;
    }

    @Override
    public ReportDraft draft(ReportContext context) {
        var content = drafter.write(type, flow.writerInstructions(), context.transcript(), context.lang());
        return new ReportDraft(type, content.topic(), content.title(), content.description(),
                flow.acceptsScreenshots() ? context.attachmentIds() : java.util.List.of());
    }

    @Override
    public ReportSubmitted submit(ReportDraft draft, ReportContext context) {
        if (draft.type() != type) {
            throw new IllegalArgumentException("The draft is a " + draft.type() + ", this kind is " + type);
        }
        return reports.store(draft, context);
    }
}
