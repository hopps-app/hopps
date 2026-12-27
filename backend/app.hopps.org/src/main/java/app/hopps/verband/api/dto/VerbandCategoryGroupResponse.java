package app.hopps.verband.api.dto;

import app.hopps.category.domain.ExtensionRule;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

@Schema(name = "VerbandCategoryGroupResponse", description = "A category group an association presets, as seen from one association: its own or one from an association above")
public record VerbandCategoryGroupResponse(
        Long id,
        String name,
        boolean required,
        @Schema(description = "The rule that applies below this association: the group's own, or a stricter one set here or between") ExtensionRule extensionRule,
        @Schema(description = "For a group from above: the rule this association's own additions follow, and the loosest it may set. Null for its own group.") ExtensionRule inheritedExtensionRule,
        @Schema(description = "Whether the group comes from an association above: then only categories within the rule and a stricter rule can be added here") boolean inherited,
        @Schema(description = "The association the group belongs to") VerbandRef verband,
        @Schema(description = "Stable id of the preset, the same as in the organizations' copies and their export files. Importing a file with this key extends the preset.") String sourceKey,
        @Schema(description = "The categories that apply below this association, in tree order") List<VerbandCategoryValueResponse> values) {
}
