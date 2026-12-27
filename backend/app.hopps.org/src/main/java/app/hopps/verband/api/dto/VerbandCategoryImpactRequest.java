package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryImpactRequest", description = "The pending state of an association's preset")
public record VerbandCategoryImpactRequest(
        @Schema(description = "Whether the group would be mandatory") boolean required) {
}
