package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** An association the platform admin creates, at the top or below another one. */
@Schema(description = "An association to create, at the top or below another association")
public record AdminVerbandInput(
        @Schema(description = "Name of the association", examples = "Landesverband Beispiel") String name,
        @Schema(description = "Unique short name: lowercase letters, digits and hyphens", examples = "landesverband-beispiel") String slug,
        @Schema(description = "Slug of the association above it, or null for a top-level association", examples = "landesverband-beispiel", nullable = true) String parentSlug) {
}
