import { ExtensionRule, VerbandCategoryGroupResponse } from '@hopps/api-client';

import { PresetRules, presetRules } from '@/components/CategoryGroups/presetRules';
import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

/** The extension rules from the strictest to the loosest. */
export const EXTENSION_RULES: ExtensionRule[] = ['NONE', 'CHILDREN_ONLY', 'FREE'];

/** The rule a new preset starts with: a uniform chart that the organizations extend by subcategories. */
export const DEFAULT_RULE: ExtensionRule = 'CHILDREN_ONLY';

/** Whether `rule` allows more than `than`; a rule below an association can only get stricter. */
export function isLooser(rule: ExtensionRule, than: ExtensionRule): boolean {
    return EXTENSION_RULES.indexOf(rule) > EXTENSION_RULES.indexOf(than);
}

/**
 * What the association may do with the categories of a preset, in the terms of the category list. Its own preset is
 * free. In one from above, the categories from above are locked, and its own additions follow the rule from above
 * (`inheritedExtensionRule`), not the stricter one it may have set for the organizations below. Mirrors the server.
 */
export function verbandPresetRules(group: VerbandCategoryGroupResponse | undefined): PresetRules {
    if (!group?.inherited) {
        return presetRules(undefined, false);
    }
    const rule = group.inheritedExtensionRule ?? 'FREE';
    return {
        bound: true,
        canPreset: false,
        fromVerband: true,
        verbandName: group.verband?.name,
        rule,
        canAddTopLevel: rule === 'FREE',
        canAddChild: rule !== 'NONE',
    };
}

/** The confirmed transactions a mandatory preset would reset to draft, over all organizations below. */
export type ReopenImpact = { affectedCount: number; organizationCount: number };

/** The numbers of a 409 REOPEN_CONFIRMATION_REQUIRED; undefined for any other failure. */
export function reopenImpact(error: unknown): ReopenImpact | undefined {
    if (getErrorStatus(error) !== 409) {
        return undefined;
    }
    const body = getErrorBody<{ code?: string; affectedCount?: number; organizationCount?: number }>(error);
    if (body?.code !== 'REOPEN_CONFIRMATION_REQUIRED') {
        return undefined;
    }
    return { affectedCount: body.affectedCount ?? 0, organizationCount: body.organizationCount ?? 0 };
}

/** Translation key for a failed change to an association's preset, by the code the server names. */
export function verbandPresetErrorKey(error: unknown): string {
    const status = getErrorStatus(error);
    if (status === 400) {
        return 'verband.presets.errors.invalid';
    }
    if (status !== 409) {
        return 'verband.presets.errors.generic';
    }
    switch (getErrorBody(error)?.code) {
        case 'PRESET_NAME_TAKEN':
            return 'verband.presets.errors.nameTaken';
        case 'PRESET_VALUE_TAKEN':
            return 'verband.presets.errors.valueTaken';
        case 'PRESET_SUBCATEGORIES_BELOW':
            return 'verband.presets.errors.subcategoriesBelow';
        case 'PRESET_LOCKED':
            return 'verband.presets.errors.locked';
        case 'EXTENSION_NOT_ALLOWED':
            return 'categoryGroups.toast.extensionNotAllowed';
        default:
            return 'verband.presets.errors.generic';
    }
}
