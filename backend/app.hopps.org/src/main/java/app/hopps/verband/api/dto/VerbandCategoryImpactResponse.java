package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryImpactResponse", description = "The confirmed transactions a mandatory preset would reset to draft, over all organizations below")
public record VerbandCategoryImpactResponse(
        @Schema(description = "Number of confirmed transactions without a value for the group") long affectedCount,
        @Schema(description = "Number of organizations with at least one of them") long organizationCount) {
}
