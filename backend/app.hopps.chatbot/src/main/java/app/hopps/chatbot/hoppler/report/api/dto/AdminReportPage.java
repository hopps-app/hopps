package app.hopps.chatbot.hoppler.report.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(description = "One page of reports")
public record AdminReportPage(@Schema(required = true) List<AdminReportItem> items,
        @Schema(description = "Index of this page, counted from 0", required = true) int page,
        @Schema(description = "Reports per page", required = true) int size,
        @Schema(description = "Reports matching the filters on all pages", required = true) long total) {
}
