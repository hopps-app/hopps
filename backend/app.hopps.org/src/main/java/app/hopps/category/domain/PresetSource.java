package app.hopps.category.domain;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Who gave a preset {@link CategoryGroup}, and so who alone may change what is preset in it. */
@Schema(name = "PresetSource", description = "Who preset a category group: OWNER (the organization's owners) or VERBAND (an association above the organization)")
public enum PresetSource {

    /** The organization's owners, with {@code MANAGE_CATEGORY_PRESETS}. */
    OWNER,

    /** An association above the organization; nobody in the organization changes it. */
    VERBAND
}
