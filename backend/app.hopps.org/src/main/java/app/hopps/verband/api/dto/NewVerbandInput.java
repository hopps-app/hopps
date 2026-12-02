package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** A sub-association to create. */
@Schema(description = "A sub-association to create")
public record NewVerbandInput(
        @Schema(description = "Name of the sub-association", examples = "Bezirk Nord") String name,
        @Schema(description = "Unique short name: lowercase letters, digits and hyphens", examples = "bezirk-nord") String slug) {
}
