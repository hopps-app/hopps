package app.hopps.verband.api.dto;

import app.hopps.category.domain.ExtensionRule;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "VerbandCategoryGroupUpdateRequest", description = "Name, mandatory flag and extension rule of an association's preset. For a preset from an association above, only a stricter rule can be set; name and mandatory flag are sent unchanged.")
public record VerbandCategoryGroupUpdateRequest(
        @NotBlank @Size(max = 255) @Schema(description = "Name of the group") String name,
        @Schema(description = "Whether a value is mandatory before a transaction can be confirmed") boolean required,
        @NotNull @Schema(description = "What may be added below this association") ExtensionRule extensionRule,
        @Schema(description = "Confirms that the affected confirmed transactions are reset to draft when the group becomes mandatory") boolean confirmReopen) {
}
