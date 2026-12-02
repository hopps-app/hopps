package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** An association the current user manages, directly or through an association above it. */
@Schema(description = "An association the current user manages, directly or through an association above it")
public record MyVerbandResponse(
        @Schema(description = "Unique short name of the association", examples = "bezirk-nord") String slug,
        @Schema(description = "Name of the association", examples = "Bezirk Nord") String name,
        @Schema(description = "Slug of the association above it, or null for a top-level association", examples = "landesverband-beispiel", nullable = true) String parentSlug) {
}
