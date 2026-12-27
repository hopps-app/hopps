package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.Report;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Writes reports as CSV for Excel: UTF-8 with a byte order mark, {@code ;} as delimiter, quoting as in RFC 4180. A cell
 * that starts with a character a spreadsheet reads as a formula gets a leading {@code '}.
 */
public final class ReportCsv {

    static final String BOM = "\uFEFF";
    private static final char DELIMITER = ';';
    private static final String NEWLINE = "\r\n";
    private static final List<String> HEADER = List.of("id", "created_at", "type", "topic", "status", "title",
            "description", "source", "name", "verein", "e-mail", "verein_id", "attachments", "answered_at");

    private ReportCsv() {
    }

    /**
     * @param attachmentCounts
     *            screenshots per report; a report that is not in the map has none
     */
    public static String write(List<Report> reports, Map<UUID, Long> attachmentCounts) {
        var csv = new StringBuilder(BOM);
        row(csv, HEADER);
        for (Report report : reports) {
            row(csv, List.of(report.getId().toString(), report.getCreatedAt().toString(), report.getType().name(),
                    report.getTopic().name(), report.getStatus().name(), report.getTitle(), report.getDescription(),
                    report.getSource().name(), nullToEmpty(report.getReporterName()),
                    nullToEmpty(report.getReporterOrgName()), nullToEmpty(report.getReporterEmail()),
                    report.getReporterOrgId() == null ? "" : report.getReporterOrgId().toString(),
                    String.valueOf(attachmentCounts.getOrDefault(report.getId(), 0L)),
                    // Questions are answered in a later step; the column keeps the format stable
                    ""));
        }
        return csv.toString();
    }

    static String cell(String value) {
        String text = value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        boolean quote = text.indexOf(DELIMITER) >= 0 || text.indexOf('"') >= 0 || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
        return quote ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    private static void row(StringBuilder csv, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                csv.append(DELIMITER);
            }
            csv.append(cell(cells.get(i)));
        }
        csv.append(NEWLINE);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
