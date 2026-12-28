package app.hopps.report.api.dto;

import app.hopps.report.domain.ReportType;
import app.hopps.report.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "A report of a logged-in person to the team")
public record SubmitReportRequest(
        @Schema(description = "What the report is about", required = true) ReportType type,
        @Schema(description = "Subject area", required = true) Topic topic,
        @Schema(description = "Short title, 3 to 140 characters", required = true) String title,
        @Schema(description = "What happened, up to 5000 characters", required = true) String description,
        @Schema(description = "Screenshots uploaded before, at most 3", nullable = true) List<UUID> attachmentIds,
        @Schema(description = "Route, app version, browser and viewport; only the team sees it", nullable = true) Map<String, String> clientMeta) {
}
