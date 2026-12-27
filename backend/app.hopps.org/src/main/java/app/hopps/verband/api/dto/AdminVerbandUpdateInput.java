package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** The new name and place of an association; its slug stays. */
@Schema(description = "The new name and place of an association; its slug stays")
public record AdminVerbandUpdateInput(
        @Schema(description = "Name of the association", examples = "Bezirk Nord") String name,
        @Schema(description = "Slug of the association to move it below, or null to make it a top-level association. Never the association itself or one below it.", examples = "landesverband-beispiel", nullable = true) String parentSlug) {
}
