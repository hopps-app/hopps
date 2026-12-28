package app.hopps.chatbot.hoppler.retention;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.domain.Message;
import app.hopps.chatbot.hoppler.conversation.repository.ConversationRepository;
import app.hopps.chatbot.hoppler.conversation.repository.MessageRepository;
import app.hopps.chatbot.hoppler.question.domain.QuestionLogEntry;
import app.hopps.chatbot.hoppler.question.repository.QuestionLogRepository;
import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.report.domain.ReportStatusChange;
import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportStatusChangeRepository;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import app.hopps.chatbot.hoppler.shared.storage.FileStorage;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class RetentionJobTest {

    @Inject
    RetentionJob job;

    @Inject
    ConversationRepository conversations;

    @Inject
    MessageRepository messages;

    @Inject
    QuestionLogRepository questions;

    @Inject
    ReportRepository reports;

    @Inject
    ReportAttachmentRepository attachments;

    @Inject
    ReportStatusChangeRepository history;

    @Inject
    FileStorage storage;

    private static Instant daysAgo(int days) {
        return Instant.now().minus(Duration.ofDays(days));
    }

    private Conversation conversation(Instant lastActivity) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var conversation = new Conversation(ConversationChannel.WEBSITE, "de", lastActivity);
            conversations.persist(conversation);
            messages.persist(Message.question(conversation.getId(), "Wie geht das?", lastActivity));
            messages.persist(Message.answer(conversation.getId(), "So.", AnswerKind.FAQ, "f1", List.of(), 1, 1,
                    lastActivity));
            return conversation;
        });
    }

    private Report report(ReportType type, ReportStatus status, Instant doneAt, UUID conversationId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var report = new Report(type, Topic.OTHER, "Titel", "Text", ReportSource.WEBSITE, daysAgo(500));
            report.setConversationId(conversationId);
            if (status != ReportStatus.NEW) {
                report.changeStatus(status, doneAt);
            }
            reports.persist(report);
            history.persist(new ReportStatusChange(report.getId(), null, ReportStatus.NEW, "test", daysAgo(500)));
            return report;
        });
    }

    private ReportAttachment screenshot(Report report, UUID conversationId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            String key = "attachments/retention/" + UUID.randomUUID() + ".png";
            storage.put(key, new byte[] { 1, 2, 3 }, "image/png");
            var attachment = new ReportAttachment(conversationId, key, "image/png", 3, 1, 1, "test", daysAgo(500));
            attachment.attachTo(report.getId());
            attachments.persist(attachment);
            return attachment;
        });
    }

    private boolean exists(Report report) {
        return QuarkusTransaction.requiringNew().call(() -> reports.findById(report.getId()) != null);
    }

    @Test
    void aTranscriptGoesAfterAMonthWithoutActivityAndTheReportKeepsItsScreenshot() {
        var old = conversation(daysAgo(31));
        var recent = conversation(daysAgo(5));
        var report = report(ReportType.BUG, ReportStatus.NEW, null, old.getId());
        var shot = screenshot(report, old.getId());

        var result = job.deleteExpired(Instant.now());

        assertTrue(result.conversations() >= 1);
        QuarkusTransaction.requiringNew().run(() -> {
            assertNull(conversations.findById(old.getId()));
            assertEquals(0, messages.countOf(old.getId()));
            assertNotNull(conversations.findById(recent.getId()));
            assertEquals(2, messages.countOf(recent.getId()));

            var kept = reports.findById(report.getId());
            assertNotNull(kept);
            assertNull(kept.getConversationId());
            var keptShot = attachments.findById(shot.getId());
            assertNotNull(keptShot);
            assertNull(keptShot.getConversationId());
        });
        assertTrue(storage.exists(shot.getStorageKey()));
    }

    @Test
    void theQuestionStatisticKeepsAYear() {
        var old = QuarkusTransaction.requiringNew().call(() -> {
            var entry = new QuestionLogEntry(ConversationChannel.APP, Topic.OTHER, AnswerKind.UNKNOWN, null,
                    "Alte Frage", daysAgo(366));
            questions.persist(entry);
            return entry;
        });
        var recent = QuarkusTransaction.requiringNew().call(() -> {
            var entry = new QuestionLogEntry(ConversationChannel.APP, Topic.OTHER, AnswerKind.UNKNOWN, null,
                    "Neue Frage", daysAgo(364));
            questions.persist(entry);
            return entry;
        });

        var result = job.deleteExpired(Instant.now());

        assertTrue(result.questions() >= 1);
        QuarkusTransaction.requiringNew().run(() -> {
            assertNull(questions.findById(old.getId()));
            assertNotNull(questions.findById(recent.getId()));
        });
    }

    @Test
    void aDoneReportGoesAYearAfterDoneWithScreenshotsAndHistory() {
        var expired = report(ReportType.BUG, ReportStatus.DONE, daysAgo(366), null);
        var shot = screenshot(expired, null);
        var recentlyDone = report(ReportType.BUG, ReportStatus.DONE, daysAgo(10), null);

        var result = job.deleteExpired(Instant.now());

        assertTrue(result.reports() >= 1);
        assertFalse(exists(expired));
        assertTrue(exists(recentlyDone));
        QuarkusTransaction.requiringNew().run(() -> {
            assertNull(attachments.findById(shot.getId()));
            assertEquals(0, history.count("reportId", expired.getId()));
        });
        assertFalse(storage.exists(shot.getStorageKey()));
    }

    @Test
    void anOpenReportStaysHoweverOldItIs() {
        var open = report(ReportType.BUG, ReportStatus.NEW, null, null);
        var inProgress = report(ReportType.FEATURE, ReportStatus.IN_PROGRESS, daysAgo(400), null);

        job.deleteExpired(Instant.now());

        assertTrue(exists(open));
        assertTrue(exists(inProgress));
    }

    @Test
    void anAnsweredQuestionGoesAfterThreeMonths() {
        var expired = QuarkusTransaction.requiringNew().call(() -> {
            var report = new Report(ReportType.QUESTION, Topic.OTHER, "Frage?", "frage", ReportSource.WEBSITE,
                    daysAgo(120));
            report.changeStatus(ReportStatus.DONE, daysAgo(10));
            report.answer(null, "Antwort", "admin", daysAgo(91));
            reports.persist(report);
            return report;
        });
        var recent = QuarkusTransaction.requiringNew().call(() -> {
            var report = new Report(ReportType.QUESTION, Topic.OTHER, "Frage?", "frage", ReportSource.WEBSITE,
                    daysAgo(120));
            report.changeStatus(ReportStatus.DONE, daysAgo(10));
            report.answer(null, "Antwort", "admin", daysAgo(89));
            reports.persist(report);
            return report;
        });

        job.deleteExpired(Instant.now());

        assertFalse(exists(expired));
        assertTrue(exists(recent));
    }
}
