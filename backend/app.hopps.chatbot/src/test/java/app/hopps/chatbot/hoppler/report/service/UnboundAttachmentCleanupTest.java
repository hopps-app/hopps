package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import app.hopps.chatbot.hoppler.shared.storage.FileStorage;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class UnboundAttachmentCleanupTest {

    @Inject
    UnboundAttachmentCleanup cleanup;

    @Inject
    ReportAttachmentRepository attachments;

    @Inject
    FileStorage storage;

    @Inject
    ConversationService conversations;

    private ReportAttachment upload(Conversation conversation, Instant at) {
        String key = "attachments/test/" + UUID.randomUUID() + ".png";
        storage.put(key, new byte[] { 1, 2, 3 }, "image/png");
        var attachment = new ReportAttachment(conversation.getId(), key, "image/png", 3, 1, 1, "test", at);
        store(attachment);
        return attachment;
    }

    @Transactional
    void store(ReportAttachment attachment) {
        attachments.persist(attachment);
    }

    @Test
    void anOldScreenshotWithoutAReportIsDeletedWithItsFile() {
        var conversation = conversations.start(ConversationChannel.WEBSITE, "de", CallerIdentity.anonymous(),
                Optional.empty());
        var old = upload(conversation, Instant.now().minus(Duration.ofHours(25)));
        var recent = upload(conversation, Instant.now().minus(Duration.ofHours(1)));

        int deleted = cleanup.deleteExpired(Instant.now());

        assertTrue(deleted >= 1);
        assertNull(attachments.findById(old.getId()));
        assertFalse(storage.exists(old.getStorageKey()));
        assertNotNull(attachments.findById(recent.getId()));
        assertTrue(storage.exists(recent.getStorageKey()));
    }

    @Test
    void aScreenshotOfAReportIsKept() {
        var conversation = conversations.start(ConversationChannel.WEBSITE, "de", CallerIdentity.anonymous(),
                Optional.empty());
        var old = upload(conversation, Instant.now().minus(Duration.ofDays(30)));
        takeByReport(old.getId());

        cleanup.deleteExpired(Instant.now());

        assertNotNull(attachments.findById(old.getId()));
        assertTrue(storage.exists(old.getStorageKey()));
        assertEquals(1, attachments.count("id", old.getId()));
    }

    @Transactional
    void takeByReport(UUID id) {
        // a report row is needed for the foreign key
        var report = new app.hopps.chatbot.hoppler.report.domain.Report(
                app.hopps.chatbot.hoppler.shared.domain.ReportType.BUG,
                app.hopps.chatbot.hoppler.shared.domain.Topic.OTHER, "Titel", "Text",
                app.hopps.chatbot.hoppler.report.domain.ReportSource.WEBSITE, Instant.now());
        reports.persist(report);
        attachments.findById(id).attachTo(report.getId());
    }

    @Inject
    app.hopps.chatbot.hoppler.report.repository.ReportRepository reports;
}
