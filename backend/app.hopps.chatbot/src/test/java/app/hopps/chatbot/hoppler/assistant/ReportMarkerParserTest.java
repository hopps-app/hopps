package app.hopps.chatbot.hoppler.assistant;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportMarkerParserTest {

    private static String run(ReportMarkerParser parser, String... chunks) {
        StringBuilder out = new StringBuilder();
        for (String chunk : chunks) {
            out.append(parser.accept(chunk));
        }
        return out.append(parser.finish()).toString();
    }

    @Test
    void theReportMarkerIsRemovedEvenWhenSplitOverChunks() {
        var parser = new ReportMarkerParser();

        String text = run(parser, "Ich schreibe einen Entwurf. [", "[rep", "ort]]");

        assertEquals("Ich schreibe einen Entwurf.", text);
        assertTrue(parser.reportRequested());
    }

    @Test
    void choicesAreTakenAndCutToFourShortOnes() {
        var parser = new ReportMarkerParser();

        String text = run(parser, "Wie oft? [[choices: a | b | b | c | d | e]]");

        assertEquals("Wie oft?", text);
        assertEquals(List.of("a", "b", "c", "d"), parser.choices());
        assertFalse(parser.reportRequested());
    }

    @Test
    void otherDoubleBracketsStayAsText() {
        var parser = new ReportMarkerParser();

        assertEquals("Das Feld [[Betrag]] fehlt.", run(parser, "Das Feld [[Betrag]] fehlt."));
        assertFalse(parser.reportRequested());
    }

    @Test
    void anOpenBracketAtTheEndIsTextAgain() {
        var parser = new ReportMarkerParser();

        assertEquals("Liste [1", run(parser, "Liste [", "1"));
    }

    @Test
    void textWithoutMarkersPassesUnchanged() {
        var parser = new ReportMarkerParser();

        assertEquals("Wie oft passiert das?", run(parser, "Wie oft ", "passiert das?"));
        assertTrue(parser.choices().isEmpty());
    }
}
