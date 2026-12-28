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
import app.hopps.chatbot.org.client.dto.OrgReportRequest;
import app.hopps.chatbot.org.service.OrgReportGateway;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import org.mockito.ArgumentCaptor;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
class ReportServiceTest {

    @Inject
    ReportService service;

    @Inject
    ReportRepository reports;

    @InjectMock
    OrgReportGateway orgReports;

    private static ReportContext context(ReportContact contact) {
        return new ReportContext(null, ConversationChannel.APP, "de", "", contact, List.of(),
                "{\"route\":\"/receipts\"}");
    }

    private static ReportDraft draft(String title, String description) {
        return new ReportDraft(ReportType.BUG, Topic.RECEIPTS, title, description, List.of());
    }

    private OrgReportRequest forwarded() {
        var captor = ArgumentCaptor.forClass(OrgReportRequest.class);
        verify(orgReports).submit(captor.capture());
        return captor.getValue();
    }

    @Test
    void aBugGoesToOrgWithTheContactOfTheToken() {
        UUID created = UUID.randomUUID();
        when(orgReports.submit(any())).thenReturn(created);
        var contact = new ReportContact(ReportSource.LOGIN, "Anna", "anna@example.org", "Verein", 7L, "sub-1");

        UUID id = service.store(draft("  Upload geht nicht ", "Nichts passiert."), context(contact)).id();

        assertEquals(created, id);
        var request = forwarded();
        assertEquals("BUG", request.type());
        assertEquals("RECEIPTS", request.topic());
        assertEquals("Upload geht nicht", request.title());
        assertEquals("LOGIN", request.source());
        assertEquals("Anna", request.name());
        assertEquals("anna@example.org", request.email());
        assertEquals("Verein", request.organizationName());
        assertEquals(7L, request.organizationId());
        assertEquals("sub-1", request.userSub());
        assertEquals("/receipts", request.clientMeta().get("route"));
    }

    @Test
    void aBugIsNotKeptInTheChatbotDatabase() {
        when(orgReports.submit(any())).thenReturn(UUID.randomUUID());
        long before = QuarkusTransaction.requiringNew().call(() -> reports.count());

        service.store(draft("Upload geht nicht", "Nichts passiert."), context(ReportContact.anonymousWebsite()));

        assertEquals(before, (long) QuarkusTransaction.requiringNew().call(() -> reports.count()));
    }

    @Test
    void aQuestionStaysInTheChatbotDatabase() {
        var contact = new ReportContact(ReportSource.LOGIN, "Anna", "anna@example.org", "Verein", 7L, "sub-1");
        var question = new ReportDraft(ReportType.QUESTION, Topic.RECEIPTS, "Wie geht das?",
                "Wie lade ich Belege hoch?",
                List.of());

        UUID id = service.store(question, context(contact)).id();

        verify(orgReports, never()).submit(any());
        var report = QuarkusTransaction.requiringNew().call(() -> reports.findById(id));
        assertEquals(ReportType.QUESTION, report.getType());
        assertEquals(ReportStatus.NEW, report.getStatus());
        assertEquals("Anna", report.getReporterName());
        assertEquals("sub-1", report.getUserSub());
    }

    @Test
    void limitsAreCheckedBeforeOrgIsAsked() {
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
        verify(orgReports, never()).submit(any());
    }
}
