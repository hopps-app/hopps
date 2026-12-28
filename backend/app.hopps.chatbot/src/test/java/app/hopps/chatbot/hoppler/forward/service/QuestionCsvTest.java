package app.hopps.chatbot.hoppler.forward.service;

import app.hopps.chatbot.hoppler.forward.domain.ForwardedQuestion;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestionCsvTest {

    private static ForwardedQuestion report(String title, String description) {
        var report = new ForwardedQuestion(Topic.RECEIPTS, title, description, ReportSource.WEBSITE,
                Instant.parse("2026-12-01T10:00:00Z"));
        report.setReporter("Anna", "anna@example.org", "Verein", 7L, null);
        return report;
    }

    @Test
    void theFileStartsWithTheByteOrderMarkAndTheHeader() {
        String csv = QuestionCsv.write(List.of());

        assertEquals("\uFEFFid;created_at;topic;status;title;description;source;name;verein;e-mail;verein_id;"
                + "answered_at\r\n", csv);
    }

    @Test
    void aRowHasTheColumnsInOrder() {
        ForwardedQuestion report = report("Upload geht nicht", "Nichts passiert.");

        String csv = QuestionCsv.write(List.of(report));

        String row = csv.split("\r\n")[1];
        assertEquals(report.getId() + ";2026-12-01T10:00:00Z;RECEIPTS;NEW;Upload geht nicht;Nichts passiert.;"
                + "WEBSITE;Anna;Verein;anna@example.org;7;", row);
    }

    @Test
    void delimitersQuotesAndLineBreaksAreQuoted() {
        assertEquals("\"a;b\"", QuestionCsv.cell("a;b"));
        assertEquals("\"sagt \"\"hallo\"\"\"", QuestionCsv.cell("sagt \"hallo\""));
        assertEquals("\"eins\r\nzwei\"", QuestionCsv.cell("eins\r\nzwei"));
        assertEquals("einfach", QuestionCsv.cell("einfach"));
        assertEquals("", QuestionCsv.cell(""));
    }

    @Test
    void cellsThatStartLikeAFormulaGetALeadingApostrophe() {
        assertEquals("'=SUM(A1)", QuestionCsv.cell("=SUM(A1)"));
        assertEquals("'+49 170", QuestionCsv.cell("+49 170"));
        assertEquals("'-1", QuestionCsv.cell("-1"));
        assertEquals("'@name", QuestionCsv.cell("@name"));
        assertTrue(QuestionCsv.cell("\tTab").startsWith("'"));
        assertTrue(QuestionCsv.cell("\rCR").startsWith("\"'"));
    }

    @Test
    void aFormulaWithADelimiterIsQuotedAfterTheApostrophe() {
        assertEquals("\"'=A1;B1\"", QuestionCsv.cell("=A1;B1"));
    }
}
