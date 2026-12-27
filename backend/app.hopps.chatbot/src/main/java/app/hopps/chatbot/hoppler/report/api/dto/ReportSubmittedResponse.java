package app.hopps.chatbot.hoppler.report.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "The report is with the hopps team")
public record ReportSubmittedResponse(@Schema(description = "Id of the stored report", required = true) UUID id) {
}
