package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.report.kind.ReportContact;
import app.hopps.chatbot.hoppler.report.kind.ReportContext;
import app.hopps.chatbot.hoppler.report.kind.ReportDraft;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@QuarkusTest
class ReportServiceTest {

    @Inject
    ReportService service;

    @Inject
    ReportRepository reports;

    private static ReportContext context(ReportContact contact) {
        return new ReportContext(null, ConversationChannel.APP, "de", "", contact, List.of(),
                "{\"route\":\"/receipts\"}");
    }

    private static ReportDraft draft(String title, String description) {
        return new ReportDraft(ReportType.BUG, Topic.RECEIPTS, title, description, List.of());
    }

    @Test
    @Transactional
    void aLoggedInReportKeepsTheContactOfTheToken() {
        var contact = new ReportContact(ReportSource.LOGIN, "Anna", "anna@example.org", "Verein", 7L, "sub-1");

        UUID id = service.store(draft("  Upload geht nicht ", "Nichts passiert."), context(contact)).id();

        var report = reports.findById(id);
        assertEquals("Upload geht nicht", report.getTitle());
        assertEquals(ReportType.BUG, report.getType());
        assertEquals(Topic.RECEIPTS, report.getTopic());
        assertEquals(ReportStatus.NEW, report.getStatus());
        assertEquals(ReportSource.LOGIN, report.getSource());
        assertEquals("Anna", report.getReporterName());
        assertEquals("anna@example.org", report.getReporterEmail());
        assertEquals("Verein", report.getReporterOrgName());
        assertEquals(7L, report.getReporterOrgId());
        assertEquals("sub-1", report.getUserSub());
    }

    @Test
    @Transactional
    void aWebsiteReportWithoutContactIsStored() {
        UUID id = service.store(draft("Upload geht nicht", "Nichts passiert."),
                context(ReportContact.anonymousWebsite())).id();

        var report = reports.findById(id);
        assertEquals(ReportSource.WEBSITE, report.getSource());
        assertNull(report.getReporterName());
        assertNull(report.getReporterEmail());
    }

    @Test
    void limitsAreChecked() {
        var contact = ReportContact.anonymousWebsite();

        assertThrows(InvalidReportException.class, () -> service.store(draft("ab", "Text"), context(contact)));
        assertThrows(InvalidReportException.class,
                () -> service.store(draft("x".repeat(141), "Text"), context(contact)));
        assertThrows(InvalidReportException.class, () -> service.store(draft("Titel", " "), context(contact)));
        assertThrows(InvalidReportException.class,
                () -> service.store(draft("Titel", "x".repeat(5001)), context(contact)));
        assertThrows(InvalidReportException.class, () -> service.store(
                new ReportDraft(ReportType.BUG, Topic.OTHER, "Titel", "Text",
                        List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())),
                context(contact)));
        assertThrows(InvalidReportException.class, () -> service.store(draft("Titel", "Text"),
                context(new ReportContact(ReportSource.WEBSITE, null, "keine-mail", null, null, null))));
    }
}
