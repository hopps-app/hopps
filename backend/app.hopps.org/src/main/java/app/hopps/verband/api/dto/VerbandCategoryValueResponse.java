package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryValueResponse", description = "A category of an association's preset")
public record VerbandCategoryValueResponse(
        Long id,
        String value,
        @Schema(description = "Id of the parent category, or null for a top-level category") Long parentId,
        @Schema(description = "Name of the parent category, or null") String parentValue,
        @Schema(description = "Whether transactions can carry this category") boolean bookable,
        int sortIndex,
        @Schema(description = "Whether an association above added the category: then this association cannot change, move or withdraw it") boolean inherited) {
}
