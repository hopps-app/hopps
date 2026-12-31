import type { BankCsvColumnMappingDto, CsvPreviewResponse } from '@hopps/api-client';

type AmountMapping = { columnMappings?: BankCsvColumnMappingDto[] };

/** Same rules as the backend (CsvImportService.isPending, CsvPreviewService.ZERO_AMOUNT), to mark rows of the preview. */
const PENDING_MARKER = 'umsatz vorgemerkt';
const ZERO_AMOUNT = /^[+-]?0+([.,]0+)?$/;

const amountColumn = (schema?: AmountMapping) => schema?.columnMappings?.find((m) => m.targetField === 'AMOUNT')?.sourceColumnIndex;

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

/** How many rows of the previewed file have an amount of zero, going by the column the schema maps to the amount. */
export function zeroAmountRows(preview: CsvPreviewResponse | null, schema?: AmountMapping): number {
    const column = amountColumn(schema);
    return column == null ? 0 : (preview?.zeroRowsByColumn?.[column] ?? 0);
}

/** Whether the import will leave out this row of a CSV preview: amount of zero, or pending and not asked for. */
export function isSkippedRow(row: string[], schema: AmountMapping | undefined, includePending: boolean): boolean {
    const column = amountColumn(schema);
    if (column != null && ZERO_AMOUNT.test(row[column]?.trim() ?? '')) return true;
    return !includePending && row.some((cell) => cell.trim().toLowerCase() === PENDING_MARKER);
}

/**
 * How many transactions the import will take, before duplicates are left out: none with an amount of zero, and pending
 * ones only when the user asked for them.
 */
export function rowsToImport(transactions: number, skipped: { pending: number; zero: number }, includePending: boolean): number {
    return Math.max(0, transactions - skipped.zero - (includePending ? 0 : skipped.pending));
}
