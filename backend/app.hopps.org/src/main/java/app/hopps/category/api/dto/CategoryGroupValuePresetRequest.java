package app.hopps.category.api.dto;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(name = "CategoryGroupValuePresetRequest", description = "Whether a category is preset")
public record CategoryGroupValuePresetRequest(
        @Schema(description = "True to preset the category (its parent with it), false to release it (its children with it)") boolean preset) {
}
