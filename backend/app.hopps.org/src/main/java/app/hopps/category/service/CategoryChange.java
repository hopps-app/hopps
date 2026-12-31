package app.hopps.category.service;

/**
 * A kind of change to a category group or one of its values, as decided by {@link CategoryGroupService#checkChange}.
 * The value passed along is named per kind.
 */
public enum CategoryChange {

    /** Mark or release the group or one of its values as preset. No value. */
    CHANGE_PRESET,

    /** Give the group another name. No value. */
    RENAME_GROUP,

    /** Make the group mandatory or optional. No value. */
    CHANGE_REQUIRED,

    /** Change the bommels the group applies to. No value. */
    ASSIGN_BOMMELS,

    /** Delete the group. No value. */
    DELETE_GROUP,

    /** Hide or show the value. Always allowed: hiding applies to this organization only. */
    HIDE_VALUE,

    /** Make the value bookable or collecting only. */
    CHANGE_BOOKABLE,

    /** Give the value another name. */
    RENAME_VALUE,

    /** Take the value from its place, to put it elsewhere (see {@link #PLACE_VALUE}). */
    MOVE_VALUE,

    /** Delete the value. */
    DELETE_VALUE,

    /**
     * Put an own value at a place, new or moved there: the value is the parent it goes under, or null for the top
     * level. Decided by the group's extension rule.
     */
    PLACE_VALUE
}
