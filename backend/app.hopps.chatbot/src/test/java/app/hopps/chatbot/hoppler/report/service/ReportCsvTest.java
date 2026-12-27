package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportCsvTest {

    private static Report report(String title, String description) {
        var report = new Report(ReportType.BUG, Topic.RECEIPTS, title, description, ReportSource.WEBSITE,
                Instant.parse("2026-12-01T10:00:00Z"));
        report.setReporter("Anna", "anna@example.org", "Verein", 7L, null);
        return report;
    }

    @Test
    void theFileStartsWithTheByteOrderMarkAndTheHeader() {
        String csv = ReportCsv.write(List.of(), Map.of());

        assertEquals("\uFEFFid;created_at;type;topic;status;title;description;source;name;verein;e-mail;verein_id;"
                + "attachments;answered_at\r\n", csv);
    }

    @Test
    void aRowHasTheColumnsInOrder() {
        Report report = report("Upload geht nicht", "Nichts passiert.");

        String csv = ReportCsv.write(List.of(report), Map.of(report.getId(), 2L));

        String row = csv.split("\r\n")[1];
        assertEquals(report.getId() + ";2026-12-01T10:00:00Z;BUG;RECEIPTS;NEW;Upload geht nicht;Nichts passiert.;"
                + "WEBSITE;Anna;Verein;anna@example.org;7;2;", row);
    }

    @Test
    void delimitersQuotesAndLineBreaksAreQuoted() {
        assertEquals("\"a;b\"", ReportCsv.cell("a;b"));
        assertEquals("\"sagt \"\"hallo\"\"\"", ReportCsv.cell("sagt \"hallo\""));
        assertEquals("\"eins\r\nzwei\"", ReportCsv.cell("eins\r\nzwei"));
        assertEquals("einfach", ReportCsv.cell("einfach"));
        assertEquals("", ReportCsv.cell(""));
    }

    @Test
    void cellsThatStartLikeAFormulaGetALeadingApostrophe() {
        assertEquals("'=SUM(A1)", ReportCsv.cell("=SUM(A1)"));
        assertEquals("'+49 170", ReportCsv.cell("+49 170"));
        assertEquals("'-1", ReportCsv.cell("-1"));
        assertEquals("'@name", ReportCsv.cell("@name"));
        assertTrue(ReportCsv.cell("\tTab").startsWith("'"));
        assertTrue(ReportCsv.cell("\rCR").startsWith("\"'"));
    }

    @Test
    void aFormulaWithADelimiterIsQuotedAfterTheApostrophe() {
        assertEquals("\"'=A1;B1\"", ReportCsv.cell("=A1;B1"));
    }
}
