package app.hopps.bankimport.api.dto;

import java.util.List;

/**
 * Response of the CSV preview endpoint: detected dialect, the first raw lines and all rows, so the user (or the schema
 * wizard) can verify that delimiter / encoding / header line look right before kicking off the import.
 */
public record CsvPreviewResponse(
        String detectedEncoding,
        String detectedDelimiter,
        boolean encodingValid,
        String encodingWarning,
        int totalLines,
        List<String> rawLines,
        List<String> headerColumns,
        List<List<String>> sampleRows,
        String fileType,
        // Rows of the whole CSV file the bank has only announced, not booked yet.
        int pendingRows,
        // Per column of the CSV file, how many booked rows hold a zero there. The amount column is only known once a
        // schema is chosen.
        List<Integer> zeroRowsByColumn) {
}
