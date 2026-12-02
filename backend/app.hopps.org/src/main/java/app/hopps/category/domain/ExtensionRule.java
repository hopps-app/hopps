package app.hopps.category.domain;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * What the admins of an organization may add to a preset {@link CategoryGroup}. Hiding preset values is always
 * possible; deleting, moving or changing them never is.
 */
@Schema(name = "ExtensionRule", description = "What may be added to a preset category group: NONE (nothing, values can only be hidden), CHILDREN_ONLY (own subcategories under preset top-level categories) or FREE (own top-level categories too)")
public enum ExtensionRule {

    /** Nothing may be added; preset values can only be hidden. */
    NONE,

    /** Own children under preset top-level values, but no own top-level values. */
    CHILDREN_ONLY,

    /** Own children and own top-level values. */
    FREE
}
