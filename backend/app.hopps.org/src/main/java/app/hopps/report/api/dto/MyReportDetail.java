package app.hopps.report.api.dto;

import app.hopps.report.domain.ReportStatus;
import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A report of the caller with what the person may see about it: no contact data of others, no team notes")
public record MyReportDetail(@Schema(required = true) UUID id, @Schema(required = true) ReportType type,
        @Schema(required = true) Topic topic, @Schema(required = true) ReportStatus status,
        @Schema(required = true) String title, @Schema(required = true) String description,
        @Schema(required = true) Instant createdAt, @Schema(required = true) Instant updatedAt,
        @Schema(description = "When the report became done, empty while it is not") Instant doneAt) {
}
