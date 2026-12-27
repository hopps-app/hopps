package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.report.FakeReportWriter;
import app.hopps.chatbot.hoppler.report.service.ReportDrafter;
import app.hopps.chatbot.hoppler.report.service.ReportService;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every kind has its own questions and its own emphasis for the draft, both from its prompt files. */
class ReportKindFlowsTest {

    private final ReportDrafter drafter = new ReportDrafter(new FakeReportWriter(), new ObjectMapper());
    private final ReportService reports = Mockito.mock(ReportService.class);

    @Test
    void aFeatureRequestAsksForGoalAudienceAndHowItIsSolvedToday() {
        var kind = new FeatureReport(drafter, reports);

        assertEquals(ReportType.FEATURE, kind.type());
        assertEquals(3, kind.flow().maxFollowUps());
        assertTrue(kind.flow().followUpInstructions().contains("Für wen soll das nützlich sein"));
        assertTrue(kind.flow().writerInstructions().contains("Wunsch"));
    }

    @Test
    void aComplaintAsksTwiceAndStaysNeutral() {
        var kind = new ComplaintReport(drafter, reports);

        assertEquals(ReportType.COMPLAINT, kind.type());
        assertEquals(2, kind.flow().maxFollowUps());
        assertTrue(kind.flow().followUpInstructions().contains("Keine Entschuldigungsfloskeln"));
        assertFalse(kind.flow().writerInstructions().isBlank());
    }
}
