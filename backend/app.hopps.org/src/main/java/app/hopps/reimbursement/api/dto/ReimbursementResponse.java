package app.hopps.reimbursement.api.dto;

import app.hopps.document.domain.Document;
import app.hopps.document.domain.UploadChannel;
import app.hopps.reimbursement.domain.Reimbursement;
import app.hopps.reimbursement.domain.ReimbursementStatus;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A receipt someone paid out of their own pocket, with where its reimbursement stands. The IBAN and the e-mail address
 * of the payee are only filled in for those who may decide on it ({@link #canDecide()}).
 */
@Schema(name = "ReimbursementResponse")
public record ReimbursementResponse(
        @Schema(description = "The receipt (document) the reimbursement belongs to") Long documentId,
        @Schema(description = "Name of the receipt, as analyzed or entered", nullable = true) String documentName,
        @Schema(description = "File name of the receipt", nullable = true) String fileName,
        @Schema(description = "Total of the receipt; null while the analysis has not run", nullable = true) BigDecimal total,
        @Schema(nullable = true) String currencyCode,
        @Schema(description = "When the purchase took place", nullable = true) Instant transactionTime,
        @Schema(nullable = true) Long bommelId,
        @Schema(nullable = true) String bommelName,
        @Schema(nullable = true) String bommelEmoji,
        @Schema(description = "Who submitted the receipt: the name typed on the upload page, or the uploading account") String submittedBy,
        UploadChannel uploadChannel,
        @Schema(nullable = true) String uploaderComment,
        Instant submittedAt,
        ReimbursementStatus status,
        @Schema(description = "Who gets the money back", nullable = true) String payeeName,
        @Schema(description = "IBAN of the payee; only for those who may decide", nullable = true) String iban,
        @Schema(description = "E-mail address of the payee; only for those who may decide", nullable = true) String email,
        @Schema(description = "Day the money was paid back", nullable = true) LocalDate reimbursedOn,
        @Schema(nullable = true) Instant decidedAt,
        @Schema(description = "Who reimbursed or rejected it", nullable = true) String decidedBy,
        @Schema(nullable = true) String rejectReason,
        @Schema(description = "Whether the current member may reimburse, reject or reopen it and change the payee") boolean canDecide) {

    public static ReimbursementResponse from(Document document, boolean canDecide) {
        Reimbursement reimbursement = document.getReimbursement();
        return new ReimbursementResponse(
                document.getId(),
                document.getName(),
                document.getFileName(),
                document.getTotal(),
                document.getCurrencyCode(),
                document.getTransactionTime(),
                document.getBommel() == null ? null : document.getBommel().id,
                document.getBommel() == null ? null : document.getBommel().getName(),
                document.getBommel() == null ? null : document.getBommel().getEmoji(),
                document.getUploadedBy(),
                document.getUploadChannel(),
                document.getUploaderComment(),
                document.getCreatedAt(),
                reimbursement.getStatus(),
                reimbursement.getPayeeName(),
                canDecide ? reimbursement.getIban() : null,
                canDecide ? reimbursement.getEmail() : null,
                reimbursement.getReimbursedOn(),
                reimbursement.getDecidedAt(),
                reimbursement.getDecidedBy(),
                reimbursement.getRejectReason(),
                canDecide);
    }
}
