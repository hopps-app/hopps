package app.hopps.document.api.dto;

import app.hopps.document.domain.AnalysisStatus;
import app.hopps.document.domain.Document;
import app.hopps.document.domain.DocumentDirection;
import app.hopps.document.domain.DocumentStatus;
import app.hopps.document.domain.ExtractionSource;
import app.hopps.document.domain.UploadChannel;
import app.hopps.reimbursement.domain.ReimbursementStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Response DTO for Document operations. Used to return document data including analysis status and results.
 */
public record DocumentResponse(
        Long id,
        // The first linked transaction, or null. Kept for clients that know one transaction per document; a split
        // document has several, see transactionIds.
        Long transactionId,
        // All transactions booked from this document in part order ("Teil 1 von n" first); empty when none exists.
        List<Long> transactionIds,
        String fileName,
        String fileContentType,
        Long fileSize,
        Long bommelId,
        boolean privatelyPaid,
        // Where the reimbursement of a privately paid receipt stands; null when it is not reimbursed through hopps
        ReimbursementStatus reimbursementStatus,
        DocumentStatus documentStatus,
        DocumentDirection direction,
        AnalysisStatus analysisStatus,
        String analysisError,
        ExtractionSource extractionSource,
        // Analysis results (may be null if analysis not complete)
        String name,
        String legalDocumentId,
        BigDecimal total,
        BigDecimal totalTax,
        String currencyCode,
        Instant transactionTime,
        // Sender information (the merchant/vendor extracted from the document)
        String senderName,
        String senderStreet,
        String senderZipCode,
        String senderCity,
        // Recipient information (the customer extracted from the document)
        String recipientName,
        // Tags
        List<String> tags,
        // Timestamps
        Instant createdAt,
        Instant updatedAt,
        String uploadedBy,
        // APP, or UPLOAD_LINK when submitted without an account through the bommel's upload link
        UploadChannel uploadChannel,
        String uploaderComment) {
    /**
     * Creates a DocumentResponse from a Document entity.
     */
    public static DocumentResponse from(Document doc) {
        List<String> tagNames = doc.getDocumentTags() != null
                ? doc.getDocumentTags()
                        .stream()
                        .map(dt -> dt.getTag().getName())
                        .collect(Collectors.toList())
                : List.of();

        return new DocumentResponse(
                doc.getId(),
                doc.getTransactionId(),
                doc.getTransactionIds(),
                doc.getFileName(),
                doc.getFileContentType(),
                doc.getFileSize(),
                doc.getBommel() != null ? doc.getBommel().id : null,
                doc.isPrivatelyPaid(),
                doc.getReimbursement().getStatus(),
                doc.getDocumentStatus(),
                doc.getDirection(),
                doc.getAnalysisStatus(),
                doc.getAnalysisError(),
                doc.getExtractionSource(),
                doc.getName(),
                doc.getLegalDocumentId(),
                doc.getTotal(),
                doc.getTotalTax(),
                doc.getCurrencyCode(),
                doc.getTransactionTime(),
                doc.getSenderName(),
                doc.getSenderStreet(),
                doc.getSenderZipCode(),
                doc.getSenderCity(),
                doc.getRecipientName(),
                tagNames,
                doc.getCreatedAt(),
                doc.getUpdatedAt(),
                doc.getUploadedBy(),
                doc.getUploadChannel(),
                doc.getUploaderComment());
    }
}
