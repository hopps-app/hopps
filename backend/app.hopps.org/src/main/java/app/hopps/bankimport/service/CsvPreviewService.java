package app.hopps.bankimport.service;

import app.hopps.bankimport.api.dto.CsvPreviewResponse;
import app.hopps.bankimport.parser.DelimiterDetector;
import app.hopps.bankimport.parser.EncodingDetector;
import app.hopps.bankimport.parser.Mt940Parser;
import app.hopps.bankimport.parser.Mt940Parser.ParsedMt940Transaction;
import app.hopps.bankimport.parser.PaypalCsvParser;
import jakarta.enterprise.context.ApplicationScoped;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Decodes a freshly uploaded CSV file and returns a small preview (encoding/delimiter detection + first 20 lines) for
 * the schema wizard. No persistence happens here — this runs synchronously in the request thread.
 */
@ApplicationScoped
public class CsvPreviewService {

    /** Maximum number of raw lines returned to the UI. Tuned for visual scanning, not full validation. */
    private static final int PREVIEW_LINES = 20;

    /** Maximum number of MT940 sample transactions returned in the preview. */
    private static final int MT940_PREVIEW_TRANSACTIONS = 5;

    /** Maximum number of PayPal movements returned in the preview. */
    private static final int PAYPAL_PREVIEW_ROWS = 8;

    public CsvPreviewResponse preview(byte[] content) {
        return preview(content, null);
    }

    /**
     * @param accountCurrency
     *            the currency of the account the file is meant for; picks the movements of a PayPal export, which may
     *            hold several currencies. Null means EUR.
     */
    public CsvPreviewResponse preview(byte[] content, String accountCurrency) {
        // Fast-path: detect MT940 before CSV processing
        if (Mt940Parser.isMt940(content)) {
            return previewMt940(content);
        }
        if (PaypalCsvParser.isPaypal(content)) {
            return previewPaypal(content, accountCurrency != null ? accountCurrency : "EUR");
        }
        Charset charset;
        String text;
        String warning = null;
        boolean encodingValid = true;
        try {
            charset = EncodingDetector.detect(content);
            text = EncodingDetector.decodeStrict(content, charset);
        } catch (IllegalArgumentException primary) {
            // Detector picked something that produced replacement chars — try Windows-1252 as the most common
            // German-bank fallback. Surface the issue regardless so the user can override the encoding manually.
            try {
                charset = EncodingDetector.FALLBACK_CHARSET;
                text = EncodingDetector.decodeStrict(content, charset);
                warning = "Detected encoding produced unreadable characters; falling back to "
                        + charset.displayName();
            } catch (IllegalArgumentException fallback) {
                charset = EncodingDetector.FALLBACK_CHARSET;
                text = new String(content, charset);
                encodingValid = false;
                warning = "Could not decode file cleanly. Please choose an encoding manually.";
            }
        }

        List<String> allLines = splitLines(text);
        List<String> rawLines = allLines.size() > PREVIEW_LINES
                ? new ArrayList<>(allLines.subList(0, PREVIEW_LINES))
                : allLines;
        char delimiter = DelimiterDetector.detect(rawLines);

        List<List<String>> sampleRows = new ArrayList<>();
        List<String> headerColumns = List.of();
        try (CSVParser parser = csvFormat(delimiter).parse(new StringReader(String.join("\n", rawLines)))) {
            int row = 0;
            for (CSVRecord record : parser) {
                List<String> values = new ArrayList<>(record.size());
                for (int i = 0; i < record.size(); i++) {
                    values.add(record.get(i));
                }
                if (row == 0) {
                    headerColumns = values;
                }
                sampleRows.add(values);
                row++;
            }
        } catch (IOException e) {
            warning = (warning == null ? "" : warning + " ") + "CSV parsing failed: " + e.getMessage();
        }

        RowCounts counts = countRows(text, delimiter, allLines.size());
        return new CsvPreviewResponse(
                charset.name(),
                String.valueOf(delimiter),
                encodingValid,
                warning,
                counts.total(),
                rawLines,
                headerColumns,
                sampleRows,
                "CSV",
                counts.pending());
    }

    /**
     * Counts over the whole file, not just the sample. A cell may hold line breaks, so rows are counted, not lines;
     * only a file that cannot be parsed to the end falls back to its lines.
     */
    private static RowCounts countRows(String text, char delimiter, int lines) {
        int total = 0;
        int pending = 0;
        try (CSVParser parser = csvFormat(delimiter).parse(new StringReader(text))) {
            for (CSVRecord record : parser) {
                total++;
                if (CsvImportService.isPending(record.toList())) {
                    pending++;
                }
            }
        } catch (IOException | UncheckedIOException e) {
            return new RowCounts(lines, 0);
        }
        return new RowCounts(total, pending);
    }

    private record RowCounts(int total, int pending) {
    }

    private static CSVFormat csvFormat(char delimiter) {
        return CSVFormat.DEFAULT.builder()
                .setDelimiter(delimiter)
                .setQuote('"')
                .setIgnoreSurroundingSpaces(true)
                .setIgnoreEmptyLines(true)
                .setAllowMissingColumnNames(true)
                .build();
    }

    /**
     * Preview of a PayPal activity export: the movements as they will be booked (top-ups as transfers, fees split off,
     * foreign currency through its conversion), in the same column layout as the MT940 preview plus the kind.
     */
    private CsvPreviewResponse previewPaypal(byte[] content, String accountCurrency) {
        String warning = null;
        boolean encodingValid = true;
        List<PaypalCsvParser.Entry> entries = List.of();
        int total = 0;
        try {
            PaypalCsvParser.Result result = PaypalCsvParser.parse(PaypalImportService.decode(content),
                    accountCurrency);
            entries = result.entries();
            total = entries.size();
            if (!result.problems().isEmpty()) {
                warning = result.problems().size() + " Zeilen können nicht importiert werden, z. B.: "
                        + result.problems().get(0).message();
            }
        } catch (IllegalArgumentException e) {
            encodingValid = !e.getMessage().contains("replacement");
            warning = e.getMessage();
        }

        List<List<String>> sampleRows = new ArrayList<>();
        for (PaypalCsvParser.Entry entry : entries.subList(0, Math.min(entries.size(), PAYPAL_PREVIEW_ROWS))) {
            sampleRows.add(Arrays.asList(
                    entry.bookingDate().toString(),
                    entry.amount().toPlainString(),
                    entry.currency(),
                    entry.purpose() != null ? entry.purpose() : "",
                    entry.counterpartyName() != null ? entry.counterpartyName() : "",
                    entry.kind().name()));
        }
        List<String> headerColumns = List.of("bookingDate", "amount", "currency", "purpose", "counterpartyName",
                "kind");
        return new CsvPreviewResponse(
                "UTF-8",
                ",",
                encodingValid,
                warning,
                total,
                List.of(),
                headerColumns,
                sampleRows,
                PaypalImportService.FILE_TYPE,
                0);
    }

    private CsvPreviewResponse previewMt940(byte[] content) {
        String text;
        String warning = null;
        Charset charset;
        boolean encodingValid = true;
        try {
            charset = EncodingDetector.detect(content);
            text = EncodingDetector.decodeStrict(content, charset);
        } catch (IllegalArgumentException e) {
            try {
                charset = EncodingDetector.FALLBACK_CHARSET;
                text = EncodingDetector.decodeStrict(content, charset);
                warning = "Detected encoding produced unreadable characters; falling back to "
                        + charset.displayName();
            } catch (IllegalArgumentException e2) {
                charset = EncodingDetector.FALLBACK_CHARSET;
                text = new String(content, charset);
                encodingValid = false;
                warning = "Could not decode file cleanly. Please choose an encoding manually.";
            }
        }

        List<ParsedMt940Transaction> transactions;
        try {
            transactions = Mt940Parser.parse(text);
        } catch (Exception e) {
            transactions = List.of();
            warning = (warning == null ? "" : warning + " ") + "MT940 parsing failed: " + e.getMessage();
        }

        int totalTransactions = transactions.size();
        List<ParsedMt940Transaction> sample = transactions.size() > MT940_PREVIEW_TRANSACTIONS
                ? transactions.subList(0, MT940_PREVIEW_TRANSACTIONS)
                : transactions;

        // Build sample rows: [date, amount, currency, purpose, counterparty]
        List<List<String>> sampleRows = new ArrayList<>();
        for (ParsedMt940Transaction tx : sample) {
            sampleRows.add(Arrays.asList(
                    tx.bookingDate() != null ? tx.bookingDate().toString() : "",
                    tx.amount() != null ? tx.amount().toPlainString() : "",
                    tx.currency() != null ? tx.currency() : "",
                    tx.purpose() != null ? tx.purpose() : "",
                    tx.counterpartyName() != null ? tx.counterpartyName() : ""));
        }

        List<String> headerColumns = List.of("bookingDate", "amount", "currency", "purpose", "counterpartyName");

        return new CsvPreviewResponse(
                charset.name(),
                null,
                encodingValid,
                warning,
                totalTransactions,
                List.of(),
                headerColumns,
                sampleRows,
                "MT940",
                0);
    }

    private static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                String line = text.substring(start, i);
                if (line.endsWith("\r")) {
                    line = line.substring(0, line.length() - 1);
                }
                lines.add(line);
                start = i + 1;
            }
        }
        if (start < text.length()) {
            lines.add(text.substring(start));
        }
        return lines;
    }
}
