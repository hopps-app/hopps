package app.hopps.chatbot.hoppler.report.api.dto;

import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.Map;

@Schema(description = "How many reports there are for each type and topic")
public record AdminReportSummary(
        @Schema(description = "Only pairs with at least one report", required = true) List<Cell> cells,
        @Schema(description = "Every status is present, also with 0", required = true) Map<ReportStatus, Long> totalsByStatus,
        @Schema(description = "All reports matching the filters", required = true) long total) {

    @Schema(description = "The reports of one type and topic")
    public record Cell(@Schema(required = true) ReportType type, @Schema(required = true) Topic topic,
            @Schema(required = true) long count) {
    }
}
