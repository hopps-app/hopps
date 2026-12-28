package app.hopps.organization.model;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** The assistant setting of an organization. */
public record AssistantSettingsInput(
        @Schema(description = "Whether the assistant Hoppler is offered to the members of the organization", examples = "true", required = true) Boolean hopplerEnabled) {
}
