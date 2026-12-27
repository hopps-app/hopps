import { describe, expect, it } from 'vitest';

import { dayBefore, hasFilters, parseFilters, serializeFilters, toQuery } from './filters';

describe('dayBefore', () => {
    it('counts today as the first of the days', () => {
        const now = new Date('2026-12-27T22:30:00Z');
        expect(dayBefore(1, now)).toBe('2026-12-27');
        expect(dayBefore(7, now)).toBe('2026-12-21');
    });

    it('reaches over the end of the month and the year', () => {
        expect(dayBefore(7, new Date('2027-01-03T10:00:00Z'))).toBe('2026-12-28');
    });

    it('goes by the day in UTC, like the backend', () => {
        expect(dayBefore(1, new Date('2026-12-27T23:59:59Z'))).toBe('2026-12-27');
    });
});

describe('parseFilters', () => {
    it('reads every filter and the page', () => {
        const { filters, page } = parseFilters(new URLSearchParams('status=NEW&type=BUG&topic=LOGIN&org=Sport&days=7&page=3'));

        expect(filters).toEqual({ status: 'NEW', type: 'BUG', topic: 'LOGIN', org: 'Sport', days: 7 });
        expect(page).toBe(2);
    });

    it('leaves out what is not valid', () => {
        const { filters, page } = parseFilters(new URLSearchParams('status=ARCHIVED&type=bug&topic=NOPE&org=%20&days=0&page=-2'));

        expect(filters).toEqual({});
        expect(page).toBe(0);
    });

    it('does not take days that are no whole number', () => {
        expect(parseFilters(new URLSearchParams('days=2.5')).filters).toEqual({});
        expect(parseFilters(new URLSearchParams('days=abc')).filters).toEqual({});
        expect(parseFilters(new URLSearchParams('days=99999')).filters).toEqual({});
    });

    it('starts at the first page without a page', () => {
        expect(parseFilters(new URLSearchParams('')).page).toBe(0);
    });
});

describe('serializeFilters', () => {
    it('writes nothing for no filters and the first page', () => {
        expect(serializeFilters({}, 0).toString()).toBe('');
    });

    it('counts the pages from 1 in the address', () => {
        expect(serializeFilters({}, 2).get('page')).toBe('3');
    });

    it('is the inverse of parseFilters', () => {
        const filters = { status: 'DONE', type: 'COMPLAINT', topic: 'BANK_ACCOUNTS', org: 'DLRG Nord', days: 30 } as const;

        expect(parseFilters(serializeFilters(filters, 4))).toEqual({ filters, page: 4 });
    });

    it('trims the search for a Verein and drops it when empty', () => {
        expect(serializeFilters({ org: '  Sport  ' }, 0).get('org')).toBe('Sport');
        expect(serializeFilters({ org: '   ' }, 0).has('org')).toBe(false);
    });
});

describe('hasFilters', () => {
    it('is false without a value', () => {
        expect(hasFilters({})).toBe(false);
        expect(hasFilters({ status: undefined })).toBe(false);
    });

    it('is true with any value', () => {
        expect(hasFilters({ topic: 'OTHER' })).toBe(true);
        expect(hasFilters({ days: 7 })).toBe(true);
    });
});

describe('toQuery', () => {
    it('turns the days into a first day', () => {
        const query = toQuery({ status: 'NEW', days: 7, org: ' Sport ' }, new Date('2026-12-27T10:00:00Z'));

        expect(query).toEqual({ status: 'NEW', type: undefined, topic: undefined, org: 'Sport', from: '2026-12-21' });
    });

    it('sends no first day without days', () => {
        expect(toQuery({}, new Date('2026-12-27T10:00:00Z')).from).toBeUndefined();
    });
});
