package app.hopps.member.api.dto;

import jakarta.validation.constraints.NotBlank;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * The organization the current user wants to act in by default.
 */
@Schema(description = "The organization to select as the current one")
public record CurrentOrganizationInput(
        @NotBlank @Schema(description = "Slug of an organization the user is a member of", examples = "buehnefrei-ev", required = true) String slug) {
}
