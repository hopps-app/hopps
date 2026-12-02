package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryValueUpdateRequest", description = "A preset category's place in the hierarchy and whether it can be booked")
public record VerbandCategoryValueUpdateRequest(
        @Schema(description = "Top-level category to move it under, or null for the top level") Long parentId,
        @Schema(description = "Whether transactions can carry this category") boolean bookable) {
}
