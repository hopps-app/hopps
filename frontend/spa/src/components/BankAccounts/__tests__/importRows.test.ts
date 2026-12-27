import type { CsvPreviewResponse } from '@hopps/api-client';
import { describe, expect, it } from 'vitest';

import { rowsToImport, transactionRows } from '../importRows';

const preview = (totalLines: number) => ({ totalLines }) as CsvPreviewResponse;

describe('transactionRows', () => {
    it('leaves out the header of a CSV file', () => {
        expect(transactionRows(preview(73), { hasHeader: true, skipLines: 0 })).toBe(72);
    });

    it('expects a header while no schema is chosen', () => {
        expect(transactionRows(preview(73), {})).toBe(72);
    });

    it('leaves out the lines the schema skips', () => {
        expect(transactionRows(preview(73), { hasHeader: false, skipLines: 3 })).toBe(70);
    });

    it('takes MT940 and PayPal counts as they are', () => {
        expect(transactionRows(preview(12))).toBe(12);
    });

    it('never goes below zero', () => {
        expect(transactionRows(preview(0), { hasHeader: true })).toBe(0);
        expect(transactionRows(null, { hasHeader: true })).toBe(0);
    });
});

describe('rowsToImport', () => {
    it('leaves out pending transactions unless they are asked for', () => {
        expect(rowsToImport(72, 1, false)).toBe(71);
        expect(rowsToImport(72, 1, true)).toBe(72);
    });
});
