package app.hopps.category.api.dto;

import app.hopps.category.domain.CategoryGroup;
import app.hopps.category.domain.ExtensionRule;
import app.hopps.category.domain.PresetSource;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;

/**
 * Lightweight view of a category group for lists and the form's applicability check — it never carries the (potentially
 * thousands of) values, only their count. Values are fetched separately via {@code GET /category-groups/{id}/values}.
 */
@Schema(name = "CategoryGroupResponse", description = "A category group without its value list")
public record CategoryGroupResponse(
        Long id,
        String name,
        boolean required,
        List<Long> bommelIds,
        long valueCount,
        @Schema(description = "The template this group was copied from, or null for a group created by hand") Long templateId,
        @Schema(description = "The template or export file this group came from, or null. Importing a file with the same key extends this group.") String sourceKey,
        @Schema(description = "Whether the group is preset: then only whoever preset it changes the group and its preset categories, others may hide them and add within the extension rule") boolean preset,
        @Schema(description = "Who preset the group, or null when it is no preset") PresetSource presetSource,
        @Schema(description = "What may be added to the group while it is preset") ExtensionRule extensionRule,
        @Schema(description = "For a group preset by an association (preset source VERBAND): the association's name, e.g. to say who it comes from; null otherwise") String presetVerbandName) {

    public static CategoryGroupResponse from(CategoryGroup group, long valueCount) {
        return from(group, valueCount, null);
    }

    public static CategoryGroupResponse from(CategoryGroup group, long valueCount, String presetVerbandName) {
        List<Long> bommelIds = group.getBommels()
                .stream()
                .map(b -> b.id)
                .toList();
        return new CategoryGroupResponse(group.getId(), group.getName(), group.isRequired(), bommelIds, valueCount,
                group.getTemplateId(), group.getSourceKey(), group.isPreset(), group.getPresetSource(),
                group.getExtensionRule(), presetVerbandName);
    }
}
