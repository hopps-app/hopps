package app.hopps.chatbot.hoppler.report.api.dto;

import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "The new status of a report")
public record UpdateReportStatusRequest(@Schema(required = true) ReportStatus status) {
}
