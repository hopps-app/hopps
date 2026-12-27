package app.hopps.chatbot.hoppler.report.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "What a website visitor gave about themselves; every value is optional")
public record ReportContactRequest(
        @Schema(description = "Name", nullable = true) String name,
        @Schema(description = "Name of the Verein", nullable = true) String organization,
        @Schema(description = "E-mail address for a reply", nullable = true) String email) {
}
