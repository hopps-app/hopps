import { describe, expect, it } from 'vitest';
import { startersFor } from '../starters';

describe('startersFor', () => {
    it('puts the question of the page first and fills up to three', () => {
        expect(startersFor('/receipts')).toEqual(['uploadReceipt', 'bommel', 'roadmap']);
        expect(startersFor('/bank-schemas')).toEqual(['bankImport', 'bommel', 'uploadReceipt']);
        expect(startersFor('/admin/categories')).toEqual(['categories', 'bommel', 'uploadReceipt']);
    });

    it('ignores the organization prefix of the app', () => {
        expect(startersFor('/v/testverein/transactions')).toEqual(['matching', 'bommel', 'uploadReceipt']);
    });

    it('offers the general questions on other pages, without duplicates', () => {
        expect(startersFor('/')).toEqual(['gettingStarted', 'bommel', 'uploadReceipt']);
        expect(startersFor('/structure')).toEqual(['bommel', 'uploadReceipt', 'roadmap']);
    });
});
