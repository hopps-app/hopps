import type { BankCsvColumnMappingDto, CsvPreviewResponse } from '@hopps/api-client';
import { describe, expect, it } from 'vitest';

import { isSkippedRow, rowsToImport, transactionRows, zeroAmountRows } from '../importRows';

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

describe('zeroAmountRows', () => {
    const zeros = { zeroRowsByColumn: [0, 5, 2] } as CsvPreviewResponse;

    it('counts in the column mapped to the amount', () => {
        expect(zeroAmountRows(zeros, { columnMappings: [{ targetField: 'AMOUNT', sourceColumnIndex: 2 }] as BankCsvColumnMappingDto[] })).toBe(2);
    });

    it('counts none while the amount column is unknown', () => {
        expect(zeroAmountRows(zeros, undefined)).toBe(0);
        expect(zeroAmountRows(zeros, { columnMappings: [] })).toBe(0);
    });
});

describe('isSkippedRow', () => {
    const schema = { columnMappings: [{ targetField: 'AMOUNT', sourceColumnIndex: 1 }] as BankCsvColumnMappingDto[] };

    it('marks pending rows unless they are asked for', () => {
        const row = ['Strom', '-80,00', 'Umsatz vorgemerkt'];
        expect(isSkippedRow(row, schema, false)).toBe(true);
        expect(isSkippedRow(row, schema, true)).toBe(false);
    });

    it('marks rows with an amount of zero either way', () => {
        const row = ['Abrechnung', '0,00', 'Umsatz gebucht'];
        expect(isSkippedRow(row, schema, false)).toBe(true);
        expect(isSkippedRow(row, schema, true)).toBe(true);
    });

    it('leaves booked rows alone, also when another column holds a zero', () => {
        expect(isSkippedRow(['0', '-0,01', 'Umsatz gebucht'], schema, false)).toBe(false);
        expect(isSkippedRow(['als Umsatz vorgemerkt', '5,00', 'Umsatz gebucht'], schema, false)).toBe(false);
    });
});

describe('rowsToImport', () => {
    it('leaves out pending transactions unless they are asked for', () => {
        expect(rowsToImport(72, { pending: 1, zero: 0 }, false)).toBe(71);
        expect(rowsToImport(72, { pending: 1, zero: 0 }, true)).toBe(72);
    });

    it('always leaves out rows with an amount of zero', () => {
        expect(rowsToImport(72, { pending: 1, zero: 2 }, false)).toBe(69);
        expect(rowsToImport(72, { pending: 1, zero: 2 }, true)).toBe(70);
    });
});
