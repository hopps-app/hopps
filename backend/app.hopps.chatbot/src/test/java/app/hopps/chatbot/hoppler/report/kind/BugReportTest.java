package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.FakeReportWriter;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.service.ReportDraftException;
import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ConversationChannel;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BugReportTest {

    private static final String DRAFT = """
            {"topic":"RECEIPTS","title":"Beleg lässt sich nicht hochladen","description":"Beim Hochladen eines PDF passiert nichts."}""";

    private final FakeReportWriter writer = new FakeReportWriter();
    private final ReportService reports = Mockito.mock(ReportService.class);
    private final BugReport bug = new BugReport(new ReportDrafter(writer, new ObjectMapper()), reports);

    private static ReportContext context(UUID... attachments) {
        return new ReportContext(UUID.randomUUID(), ConversationChannel.APP, "de",
                "Person: Der Upload geht nicht.", new ReportContact(ReportSource.LOGIN, "Anna", "anna@example.org",
                        "Verein", 1L, "sub-1"),
                List.of(attachments), null);
    }

    @Test
    void aBugKindAsksUpToThreeQuestionsAndTakesScreenshots() {
        assertEquals(ReportType.BUG, bug.type());
        assertEquals(3, bug.flow().maxFollowUps());
        assertTrue(bug.flow().acceptsScreenshots());
        assertTrue(bug.flow().followUpInstructions().contains("Fehler"));
        assertFalse(bug.flow().writerInstructions().isBlank());
    }

    @Test
    void theDraftComesFromTheWriterAndNothingIsStored() {
        writer.answer(DRAFT);
        UUID screenshot = UUID.randomUUID();

        ReportDraft draft = bug.draft(context(screenshot));

        assertEquals(ReportType.BUG, draft.type());
        assertEquals(Topic.RECEIPTS, draft.topic());
        assertEquals("Beleg lässt sich nicht hochladen", draft.title());
        assertEquals(List.of(screenshot), draft.attachmentIds());
        assertEquals("BUG", writer.lastType);
        assertTrue(writer.lastInstructions.contains("Fehlerbericht"));
        assertTrue(writer.lastTopics.contains("RECEIPTS"));
        Mockito.verifyNoInteractions(reports);
    }

    @Test
    void anUnusableAnswerIsAskedForOnceMore() {
        writer.answer("Gern, hier ist der Entwurf.", DRAFT);

        ReportDraft draft = bug.draft(context());

        assertEquals(2, writer.calls);
        assertEquals("Beleg lässt sich nicht hochladen", draft.title());
    }

    @Test
    void twoUnusableAnswersFailTheDraft() {
        writer.answer("kein json", "{\"title\":\"\",\"description\":\"\"}");

        assertThrows(ReportDraftException.class, () -> bug.draft(context()));
        assertEquals(2, writer.calls);
    }

    @Test
    void anUnknownTopicBecomesOther() {
        writer.answer("{\"topic\":\"ERFUNDEN\",\"title\":\"Titel\",\"description\":\"Text\"}");

        assertEquals(Topic.OTHER, bug.draft(context()).topic());
    }

    @Test
    void confirmingStoresTheDraftOfThisKind() {
        var draft = new ReportDraft(ReportType.BUG, Topic.RECEIPTS, "Titel", "Text", List.of());
        var context = context();
        var stored = new ReportSubmitted(UUID.randomUUID());
        Mockito.when(reports.store(draft, context)).thenReturn(stored);

        assertEquals(stored, bug.submit(draft, context));

        ArgumentCaptor<ReportDraft> captor = ArgumentCaptor.forClass(ReportDraft.class);
        Mockito.verify(reports).store(captor.capture(), Mockito.eq(context));
        assertEquals(ReportType.BUG, captor.getValue().type());
    }

    @Test
    void aDraftOfAnotherKindIsRefused() {
        var draft = new ReportDraft(ReportType.FEATURE, Topic.OTHER, "Titel", "Text", List.of());

        assertThrows(IllegalArgumentException.class, () -> bug.submit(draft, context()));
        Mockito.verifyNoInteractions(reports);
    }
}
