package app.hopps.reimbursement.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** The payee of a reimbursement. Every field is optional; blank values clear it. */
@Schema(name = "ReimbursementPayeeRequest")
public record ReimbursementPayeeRequest(
        @Schema(description = "Who gets the money back", maxLength = 255, nullable = true) String payeeName,
        @Schema(description = "IBAN of the payee, in any spacing", nullable = true) String iban,
        @Schema(description = "E-mail address the payee is told about the decision at", maxLength = 255, nullable = true) String email) {
}
