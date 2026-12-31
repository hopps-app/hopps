import { ApiException } from '@hopps/api-client';
import { describe, expect, it } from 'vitest';

import { categoryErrorKey, presetRules, rowActions, verbandTextOptions } from '../presetRules';

const own = { preset: false, childCount: 0 };
const preset = { preset: true, childCount: 0 };

function conflict(code?: string) {
    return new ApiException('Conflict', 409, code ? JSON.stringify({ code, message: '…' }) : '', {}, null);
}

describe('presetRules', () => {
    it('leaves a group that is no preset free for everyone', () => {
        const rules = presetRules({ preset: false, extensionRule: 'FREE' }, false);
        expect(rules).toMatchObject({ bound: false, canPreset: false, canAddTopLevel: true, canAddChild: true });
    });

    it('lets whoever may preset change the presets of a group, also of one that is no preset yet', () => {
        expect(presetRules({ preset: false }, true)).toMatchObject({ bound: false, canPreset: true });
        expect(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'NONE' }, true)).toMatchObject({
            bound: false,
            canPreset: true,
            canAddTopLevel: true,
            canAddChild: true,
        });
    });

    it('binds an admin to a preset group and its extension rule', () => {
        expect(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'NONE' }, false)).toMatchObject({
            bound: true,
            canPreset: false,
            canAddTopLevel: false,
            canAddChild: false,
        });
        expect(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }, false)).toMatchObject({
            canAddTopLevel: false,
            canAddChild: true,
        });
        expect(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'FREE' }, false)).toMatchObject({
            canAddTopLevel: true,
            canAddChild: true,
        });
    });

    it('binds everyone in the organization to a group the association presets', () => {
        const rules = presetRules({ preset: true, presetSource: 'VERBAND', extensionRule: 'CHILDREN_ONLY' }, true);
        expect(rules).toMatchObject({ bound: true, canPreset: false, fromVerband: true, canAddTopLevel: false, canAddChild: true });
    });

    it('names the association that presets the group in its texts, when the organization knows it', () => {
        const named = presetRules({ preset: true, presetSource: 'VERBAND', presetVerbandName: 'Landesverband Beispiel', extensionRule: 'FREE' }, false);
        expect(named.verbandName).toBe('Landesverband Beispiel');
        expect(verbandTextOptions(named)).toEqual({ context: 'named', verband: 'Landesverband Beispiel' });
        // without a name the general texts about "the association" stay
        expect(verbandTextOptions(presetRules({ preset: true, presetSource: 'VERBAND', extensionRule: 'FREE' }, false))).toEqual({});
        // an owner's preset names nobody, whatever the response says
        expect(presetRules({ preset: true, presetSource: 'OWNER', presetVerbandName: 'X', extensionRule: 'FREE' }, false).verbandName).toBeUndefined();
    });

    it('treats a group being created as free', () => {
        expect(presetRules(undefined, false)).toMatchObject({ bound: false, canPreset: false, canAddTopLevel: true });
    });
});

describe('rowActions', () => {
    const childrenOnly = presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }, false);
    const none = presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'NONE' }, false);
    const free = presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'FREE' }, false);

    it('only hides a preset category, and adds below it within the rule', () => {
        expect(rowActions(childrenOnly, preset)).toEqual({
            locked: true,
            addChild: true,
            changeBookable: false,
            move: false,
            moveToTopLevel: false,
            rename: false,
            remove: false,
            removeBlocked: false,
        });
        expect(rowActions(none, preset).addChild).toBe(false);
    });

    it('moves an own category only where the rule allows it', () => {
        expect(rowActions(childrenOnly, { ...own, parent: 'Sport' })).toMatchObject({ locked: false, move: true, moveToTopLevel: false });
        expect(rowActions(free, { ...own, parent: 'Sport' })).toMatchObject({ move: true, moveToTopLevel: true });
        expect(rowActions(none, own)).toMatchObject({ move: false, addChild: false, changeBookable: true, remove: true });
    });

    it('refuses to delete an own parent whose children would become top-level categories against the rule', () => {
        expect(rowActions(childrenOnly, { ...own, childCount: 2 })).toMatchObject({ remove: false, removeBlocked: true });
        expect(rowActions(free, { ...own, childCount: 2 })).toMatchObject({ remove: true, removeBlocked: false });
        expect(rowActions(childrenOnly, own)).toMatchObject({ remove: true });
    });

    it('allows everything to whoever presets the group', () => {
        const presetter = presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'NONE' }, true);
        expect(rowActions(presetter, { ...preset, childCount: 3 })).toEqual({
            locked: false,
            addChild: true,
            changeBookable: true,
            move: true,
            moveToTopLevel: true,
            rename: true,
            remove: true,
            removeBlocked: false,
        });
    });

    it('never offers subcategories below a subcategory', () => {
        expect(rowActions(free, { ...own, parent: 'Sport' }).addChild).toBe(false);
    });
});

describe('categoryErrorKey', () => {
    it('names the preset and the extension rule as the reason of a refusal', () => {
        expect(categoryErrorKey(conflict('PRESET_LOCKED'))).toBe('categoryGroups.toast.presetLocked');
        expect(categoryErrorKey(conflict('EXTENSION_NOT_ALLOWED'))).toBe('categoryGroups.toast.extensionNotAllowed');
    });

    it('falls back to the given text for other conflicts and to the generic one otherwise', () => {
        expect(categoryErrorKey(conflict(), 'categoryGroups.toast.lastSelectable')).toBe('categoryGroups.toast.lastSelectable');
        expect(categoryErrorKey(conflict())).toBe('categoryGroups.toast.error');
        expect(categoryErrorKey(new Error('boom'))).toBe('categoryGroups.toast.error');
    });
});
