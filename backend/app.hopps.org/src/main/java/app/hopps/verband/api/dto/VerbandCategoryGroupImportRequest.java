package app.hopps.verband.api.dto;

import app.hopps.category.api.dto.CategoryGroupExport;
import app.hopps.category.domain.ExtensionRule;
import jakarta.validation.constraints.NotNull;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryGroupImportRequest", description = "An export file of a category group to bring into an association as a preset")
public record VerbandCategoryGroupImportRequest(
        @NotNull @Schema(description = "The content of the export file") CategoryGroupExport file,
        @Schema(description = "What the organizations and sub-associations below may add to a new preset; FREE when left out. Ignored when the file extends an existing preset.") ExtensionRule extensionRule,
        @Schema(description = "Confirms that the confirmed transactions a new mandatory preset affects in the organizations below are reset to draft; without it, such an import answers 409 REOPEN_CONFIRMATION_REQUIRED") boolean confirmReopen) {
}
