package app.hopps.chatbot.hoppler.report.kind;

import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportKindsTest {

    /** A kind that exists only here: a new kind needs no change in the registry. */
    private record FakeKind(ReportType type) implements ReportKind {

        @Override
        public ReportFlow flow() {
            return new ReportFlow(0, false, "", "");
        }

        @Override
        public ReportDraft draft(ReportContext context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ReportSubmitted submit(ReportDraft draft, ReportContext context) {
            throw new UnsupportedOperationException();
        }
    }

    @Test
    void aKindIsFoundByItsTypeAndByTheModeOfAMessage() {
        var bug = new FakeKind(ReportType.BUG);
        var feature = new FakeKind(ReportType.FEATURE);
        var kinds = new ReportKinds(List.of(feature, bug));

        assertSame(bug, kinds.get(ReportType.BUG).orElseThrow());
        assertSame(feature, kinds.forMode(MessageMode.FEATURE).orElseThrow());
        assertSame(bug, kinds.forMode(MessageMode.BUG).orElseThrow());
        assertEquals(List.of(bug, feature), kinds.all());
    }

    @Test
    void aPlainQuestionStartsNoReport() {
        var kinds = new ReportKinds(List.of(new FakeKind(ReportType.BUG)));

        assertTrue(kinds.forMode(MessageMode.ASK).isEmpty());
    }

    @Test
    void aModeWithoutAKindGivesNothing() {
        var kinds = new ReportKinds(List.of(new FakeKind(ReportType.BUG)));

        assertTrue(kinds.forMode(MessageMode.COMPLAINT).isEmpty());
        assertTrue(kinds.get(ReportType.QUESTION).isEmpty());
    }

    @Test
    void twoKindsOfTheSameTypeAreRefused() {
        assertThrows(IllegalStateException.class,
                () -> new ReportKinds(List.of(new FakeKind(ReportType.BUG), new FakeKind(ReportType.BUG))));
    }
}
