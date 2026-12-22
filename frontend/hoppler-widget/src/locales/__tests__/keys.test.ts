import { describe, expect, it } from 'vitest';
import de from '../de.json';
import en from '../en.json';
import { flatten } from './flatten';

describe('locales', () => {
    it('have the same keys in German and English', () => {
        expect(Object.keys(flatten(en)).sort()).toEqual(Object.keys(flatten(de)).sort());
    });

    it('have no empty texts', () => {
        expect(Object.entries(flatten(de)).filter(([, text]) => text.trim() === '')).toEqual([]);
        expect(Object.entries(flatten(en)).filter(([, text]) => text.trim() === '')).toEqual([]);
    });

    it('use the same placeholders in both languages', () => {
        const placeholders = (text: string) => (text.match(/{{\w+}}/g) ?? []).sort();
        const german = flatten(de);
        const english = flatten(en);
        const mismatched = Object.keys(german).filter(key => JSON.stringify(placeholders(german[key])) !== JSON.stringify(placeholders(english[key] ?? '')));
        expect(mismatched).toEqual([]);
    });
});
