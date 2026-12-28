import { describe, expect, it } from 'vitest';

import { changedFields } from './diff';

describe('changedFields', () => {
    const base = { topic: 'OTHER', question: 'Frage', variants: ['a'], channels: ['APP', 'WEBSITE'], answer: { de: 'Antwort', en: 'Answer' } };

    it('names the fields that differ', () => {
        const after = { ...base, question: 'Neue Frage', answer: { de: 'Antwort', en: 'Other' } };
        expect(changedFields(base, after)).toEqual(['question', 'answerEn']);
    });

    it('finds no change in the same entry, whatever the order of the channels', () => {
        expect(changedFields(base, { ...base, channels: ['WEBSITE', 'APP'] })).toEqual([]);
    });

    it('treats a removed English answer as a change', () => {
        expect(changedFields(base, { ...base, answer: { de: 'Antwort' } })).toEqual(['answerEn']);
    });

    it('compares nothing without both states', () => {
        expect(changedFields(null, base)).toEqual([]);
        expect(changedFields(base, null)).toEqual([]);
    });
});
