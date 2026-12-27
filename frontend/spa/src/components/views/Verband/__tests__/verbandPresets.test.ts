import { ApiException } from '@hopps/api-client';
import { describe, expect, it } from 'vitest';

import { verbandPresetErrorKey } from '../verbandPresets';

import de from '@/locales/de.json';
import en from '@/locales/en.json';
import uk from '@/locales/uk.json';

function failure(status: number, body?: object) {
    return new ApiException('Failed', status, body ? JSON.stringify(body) : '', {}, null);
}

function lookup(messages: unknown, key: string): unknown {
    return key.split('.').reduce<unknown>((node, part) => (node as Record<string, unknown> | undefined)?.[part], messages);
}

describe('verbandPresetErrorKey', () => {
    it.each([
        [failure(400), 'verband.presets.errors.invalid'],
        [failure(409, { code: 'PRESET_NAME_TAKEN' }), 'verband.presets.errors.nameTaken'],
        [failure(409, { code: 'PRESET_VALUE_TAKEN' }), 'verband.presets.errors.valueTaken'],
        [failure(409, { code: 'PRESET_SUBCATEGORIES_BELOW' }), 'verband.presets.errors.subcategoriesBelow'],
        [failure(409, { code: 'PRESET_LOCKED' }), 'verband.presets.errors.locked'],
        [failure(409, { code: 'EXTENSION_NOT_ALLOWED' }), 'categoryGroups.toast.extensionNotAllowed'],
        [failure(409, { code: 'SOMETHING_ELSE' }), 'verband.presets.errors.generic'],
        [failure(500), 'verband.presets.errors.generic'],
    ])('maps the failure to its text (%#)', (error, key) => {
        expect(verbandPresetErrorKey(error)).toBe(key);
        for (const messages of [de, en, uk]) {
            expect(typeof lookup(messages, key)).toBe('string');
        }
    });
});
