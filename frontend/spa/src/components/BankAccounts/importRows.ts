import type { CsvPreviewResponse } from '@hopps/api-client';

/** The part of a CSV schema or template that says which rows of the file are no transactions. */
type RowLayout = { hasHeader?: boolean; skipLines?: number };

/**
 * How many transactions the previewed file holds: the rows without the header and the lines the schema skips. MT940 and
 * PayPal previews count transactions already, so they pass no layout.
 */
export function transactionRows(preview: CsvPreviewResponse | null, layout?: RowLayout): number {
    const total = preview?.totalLines ?? 0;
    if (!layout) return total;
    return Math.max(0, total - (layout.skipLines ?? 0) - ((layout.hasHeader ?? true) ? 1 : 0));
}

/** How many of them the import will take, before duplicates are left out: pending ones only when the user asked for them. */
export function rowsToImport(transactions: number, pendingRows: number, includePending: boolean): number {
    return includePending ? transactions : Math.max(0, transactions - pendingRows);
}
