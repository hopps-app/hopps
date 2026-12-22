import { describe, expect, it } from 'vitest';
import de from '../de.json';
import { flatten } from './flatten';

// German texts address nobody directly: neither "Sie" nor "du" (same rule as the SPA, see issue #869). Instructions
// use the infinitive ("Bitte alle Pflichtfelder ausfüllen"). Imperatives without a pronoun are not caught here.
const FORMAL = /\b(Sie|Ihr|Ihre|Ihren|Ihrem|Ihrer|Ihres|Ihnen)\b/;
const INFORMAL = /\b(du|dich|dir|dein\w*)\b/i;

describe('de.json', () => {
    it('addresses the user neither formally nor informally', () => {
        const offending = Object.entries(flatten(de))
            .filter(([, text]) => FORMAL.test(text) || INFORMAL.test(text))
            .map(([key, text]) => `${key}: ${text}`);
        expect(offending).toEqual([]);
    });
});
