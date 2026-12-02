import { CategoryGroupResponse, ExtensionRule } from '@hopps/api-client';

import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

/**
 * What the current user may do with a category group, given what is preset in it. Mirrors the server's checks
 * (`CategoryGroupService.checkChange`), so the dialog offers only what the server accepts; the server decides anyway.
 */
export type PresetRules = {
    /** The group is preset and binds the user: preset categories can only be hidden, additions follow the rule. */
    bound: boolean;
    /** The user decides what is preset in the group (MANAGE_CATEGORY_PRESETS, and the group is not the association's). */
    canPreset: boolean;
    /** The association presets the group; nobody in the organization changes that. */
    fromVerband: boolean;
    rule: ExtensionRule;
    /** New top-level categories can be added. */
    canAddTopLevel: boolean;
    /** New subcategories can be added below a top-level category. */
    canAddChild: boolean;
};

type PresetState = Pick<CategoryGroupResponse, 'preset' | 'presetSource' | 'extensionRule'>;

/** The rules for a group; a group still being created (undefined) is free. */
export function presetRules(group: PresetState | undefined, mayPreset: boolean): PresetRules {
    const fromVerband = group?.presetSource === 'VERBAND';
    const canPreset = group != null && mayPreset && !fromVerband;
    const bound = !!group?.preset && !canPreset;
    const rule = group?.extensionRule ?? 'FREE';
    return {
        bound,
        canPreset,
        fromVerband,
        rule,
        canAddTopLevel: !bound || rule === 'FREE',
        canAddChild: !bound || rule !== 'NONE',
    };
}

/** Which actions a category row offers under the given rules. */
export type RowActions = {
    /** A preset category the user is bound by: shown with a lock, it can only be hidden. */
    locked: boolean;
    addChild: boolean;
    changeBookable: boolean;
    /** Can be moved at all (under the rule NONE an own category stays where it is). */
    move: boolean;
    /** The top level is a place to move it to. */
    moveToTopLevel: boolean;
    remove: boolean;
    /** Removing is refused because the children would become top-level categories against the rule. */
    removeBlocked: boolean;
};

export function rowActions(rules: PresetRules, row: { preset?: boolean; parent?: string; childCount: number }): RowActions {
    const isChild = row.parent != null;
    if (!rules.bound) {
        return { locked: false, addChild: !isChild, changeBookable: true, move: true, moveToTopLevel: true, remove: true, removeBlocked: false };
    }
    const addChild = !isChild && rules.canAddChild;
    if (row.preset) {
        return { locked: true, addChild, changeBookable: false, move: false, moveToTopLevel: false, remove: false, removeBlocked: false };
    }
    const removeBlocked = row.childCount > 0 && rules.rule !== 'FREE';
    return {
        locked: false,
        addChild,
        changeBookable: true,
        move: rules.rule !== 'NONE',
        moveToTopLevel: rules.rule === 'FREE',
        remove: !removeBlocked,
        removeBlocked,
    };
}

/**
 * Translation key for a failed change to a category group: the preset or the extension rule when the server names
 * them, `conflictKey` for another conflict, otherwise the generic error.
 */
export function categoryErrorKey(error: unknown, conflictKey = 'categoryGroups.toast.error'): string {
    if (getErrorStatus(error) !== 409) {
        return 'categoryGroups.toast.error';
    }
    switch (getErrorBody(error)?.code) {
        case 'PRESET_LOCKED':
            return 'categoryGroups.toast.presetLocked';
        case 'EXTENSION_NOT_ALLOWED':
            return 'categoryGroups.toast.extensionNotAllowed';
        default:
            return conflictKey;
    }
}
