package app.hopps.reimbursement.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.LocalDate;

/** Marks a reimbursement as paid back. */
@Schema(name = "ReimburseRequest")
public record ReimburseRequest(
        @Schema(description = "Day the money was paid back; today when missing", nullable = true) LocalDate reimbursedOn) {
}
