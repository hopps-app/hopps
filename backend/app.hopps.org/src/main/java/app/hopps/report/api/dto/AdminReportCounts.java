package app.hopps.report.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "What waits for the team, for the badge of the menu")
public record AdminReportCounts(
        @Schema(description = "Reports that nobody has opened yet", required = true) long newReports) {
}
