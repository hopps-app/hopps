package app.hopps.verband.api.dto;

import app.hopps.category.api.dto.CategoryValueEntry;
import app.hopps.category.domain.ExtensionRule;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(name = "VerbandCategoryGroupCreateRequest", description = "A category group an association presets for every organization below it")
public record VerbandCategoryGroupCreateRequest(
        @NotBlank @Size(max = 255) @Schema(description = "Name of the group", examples = "Kostenstellen") String name,
        @Schema(description = "Whether a value is mandatory before a transaction can be confirmed, in every organization below") boolean required,
        @Schema(description = "What the organizations and sub-associations below may add; FREE when left out") ExtensionRule extensionRule,
        @Schema(description = "The categories with their hierarchy (order preserved); hidden is ignored") List<CategoryValueEntry> values,
        @Schema(description = "Confirms that the confirmed transactions a mandatory group affects in the organizations below are reset to draft; without it, such a change answers 409 REOPEN_CONFIRMATION_REQUIRED") boolean confirmReopen) {
}
