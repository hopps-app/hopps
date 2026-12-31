package app.hopps.reimbursement.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Rejects a reimbursement. */
@Schema(name = "RejectReimbursementRequest", requiredProperties = "reason")
public record RejectReimbursementRequest(
        @Schema(description = "Why it is not paid back; sent to the payee", maxLength = 2000) String reason) {
}
