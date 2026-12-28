package app.hopps.chatbot.hoppler.retention;

import app.hopps.chatbot.hoppler.conversation.repository.ConversationRepository;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.report.service.AdminReportService;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.NotFoundException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Deletes what is kept for longer than its purpose needs: transcripts after a time without activity, the question
 * statistic after its period, done reports and answered questions with their screenshots. Open reports stay.
 * Screenshots no report took have their own cleanup.
 */
@ApplicationScoped
public class RetentionJob {

    private static final Logger LOG = Logger.getLogger(RetentionJob.class);

    /** Reports deleted in one run per round; the next round takes the rest. */
    private static final int BATCH = 200;

    /** What one run deleted. */
    public record Result(int conversations, int questions, int reports) {
    }

    private final ConversationRepository conversations;
    private final QuestionLogRepository questions;
    private final ReportRepository reports;
    private final AdminReportService reportService;
    private final Duration transcripts;
    private final Duration questionLog;
    private final Duration reportsAfterDone;
    private final Duration answeredQuestions;
    private final Clock clock = Clock.systemUTC();

    public RetentionJob(ConversationRepository conversations, QuestionLogRepository questions,
            ReportRepository reports, AdminReportService reportService,
            @ConfigProperty(name = "hoppler.retention.transcripts") Duration transcripts,
            @ConfigProperty(name = "hoppler.retention.question-log") Duration questionLog,
            @ConfigProperty(name = "hoppler.retention.reports-after-done") Duration reportsAfterDone,
            @ConfigProperty(name = "hoppler.retention.answered-questions") Duration answeredQuestions) {
        this.conversations = conversations;
        this.questions = questions;
        this.reports = reports;
        this.reportService = reportService;
        this.transcripts = transcripts;
        this.questionLog = questionLog;
        this.reportsAfterDone = reportsAfterDone;
        this.answeredQuestions = answeredQuestions;
    }

    @Scheduled(cron = "{hoppler.retention.cron}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        Result result = deleteExpired(clock.instant());
        LOG.infof("Retention: deleted %d conversations, %d questions, %d reports", result.conversations(),
                result.questions(), result.reports());
    }

    public Result deleteExpired(Instant now) {
        int conversationCount = conversations.deleteInactiveBefore(now.minus(transcripts));
        int questionCount = questions.deleteBefore(now.minus(questionLog));
        return new Result(conversationCount, questionCount, deleteExpiredReports(now));
    }

    /** One report at a time: its screenshots go first, and a report that fails stays for the next run. */
    private int deleteExpiredReports(Instant now) {
        int deleted = 0;
        List<UUID> expired = reports.findExpiredIds(now.minus(reportsAfterDone), now.minus(answeredQuestions), BATCH);
        for (UUID id : expired) {
            try {
                reportService.delete(id, "retention");
                deleted++;
            } catch (NotFoundException e) {
                // Deleted meanwhile by the team
            } catch (RuntimeException e) {
                LOG.warnf(e, "The report %s could not be deleted, trying again next time", id);
            }
        }
        return deleted;
    }
}
