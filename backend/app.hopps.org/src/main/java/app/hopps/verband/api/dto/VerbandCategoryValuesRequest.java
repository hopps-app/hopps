package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(name = "VerbandCategoryValuesRequest", description = "Categories to add to an association's preset")
public record VerbandCategoryValuesRequest(
        @Schema(description = "Categories to add; those the preset has already are left as they are") List<String> values,
        @Schema(description = "Top-level category to add them under, or null for the top level") Long parentId) {
}
