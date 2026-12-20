import { describe, expect, it } from 'vitest';
import de from '../de.json';
import en from '../en.json';

describe('locales', () => {
    it('have the same keys in German and English', () => {
        expect(Object.keys(en).sort()).toEqual(Object.keys(de).sort());
    });

    it('have no empty texts', () => {
        expect(Object.entries({ ...de }).filter(([, text]) => text.trim() === '')).toEqual([]);
        expect(Object.entries({ ...en }).filter(([, text]) => text.trim() === '')).toEqual([]);
    });
});
