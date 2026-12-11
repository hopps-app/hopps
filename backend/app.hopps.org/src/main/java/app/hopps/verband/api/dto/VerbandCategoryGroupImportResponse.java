package app.hopps.verband.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryGroupImportResponse", description = "The outcome of importing a file into an association")
public record VerbandCategoryGroupImportResponse(
        VerbandCategoryGroupResponse group,
        @Schema(description = "True when a new preset was created, false when the file extended an existing one") boolean created,
        @Schema(description = "Number of categories added") int addedValues) {
}
