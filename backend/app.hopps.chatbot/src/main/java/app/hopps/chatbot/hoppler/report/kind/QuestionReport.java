package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.service.ReportContent;
import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import jakarta.inject.Singleton;
import org.jboss.logging.Logger;

import java.util.List;

/**
 * A question Hoppler could not answer, forwarded to the team. Asks nothing and takes no screenshots. The transcript of
 * the context is the question as the person typed it: it stays the description and never changes, the title is its
 * rewording by the model. When the model gives no usable text, the typed question is the title.
 */
@Singleton
public class QuestionReport extends AbstractReportKind {

    private static final Logger LOG = Logger.getLogger(QuestionReport.class);
    static final int TITLE_MAX = 140;

    private final ReportDrafter drafter;

    public QuestionReport(ReportDrafter drafter, ReportService reports) {
        super(ReportType.QUESTION, ReportFlow.writerOnly("question"), drafter, reports);
        this.drafter = drafter;
    }

    @Override
    public ReportDraft draft(ReportContext context) {
        String question = context.transcript().strip();
        try {
            ReportContent content = drafter.write(ReportType.QUESTION, flow().writerInstructions(), question,
                    context.lang());
            return new ReportDraft(ReportType.QUESTION, content.topic(), content.title(), question, List.of());
        } catch (RuntimeException e) {
            LOG.warn("The rewording of the question failed, the typed question is the title", e);
            return new ReportDraft(ReportType.QUESTION, Topic.OTHER, cut(question), question, List.of());
        }
    }

    private static String cut(String text) {
        return text.length() <= TITLE_MAX ? text : text.substring(0, TITLE_MAX).stripTrailing();
    }
}
