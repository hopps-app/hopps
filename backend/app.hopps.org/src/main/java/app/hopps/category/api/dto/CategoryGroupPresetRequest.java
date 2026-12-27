package app.hopps.category.api.dto;

import app.hopps.category.domain.ExtensionRule;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "CategoryGroupPresetRequest", description = "Whether a category group is preset, and what may be added to it then")
public record CategoryGroupPresetRequest(
        @Schema(description = "True to preset the group, false to release it: then all of its categories become the organization's own and the rule goes back to FREE") boolean preset,
        @Schema(description = "What admins may add while the group is preset. Left out, the current rule stays.") ExtensionRule extensionRule) {
}
