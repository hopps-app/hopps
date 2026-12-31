package app.hopps.category.domain;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * How the values of a group are ordered in a list. Always as a tree: a top-level value is directly followed by its
 * children, and only the order of the top-level values and, within each, of the children changes.
 */
@Schema(name = "ValueSort", description = "Order of a group's values, a parent always followed by its children: CREATION as they were added (default), NAME_ASC and NAME_DESC by name, NEWEST the last added first")
public enum ValueSort {

    /** In the order the values were added. */
    CREATION,

    /** A to Z, ignoring case; umlauts sort with their base letter. */
    NAME_ASC,

    /** Z to A. */
    NAME_DESC,

    /** The value added last first. */
    NEWEST
}
