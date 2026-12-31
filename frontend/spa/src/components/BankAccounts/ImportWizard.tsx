import type { CsvPreviewResponse } from '@hopps/api-client';
import { useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle, Info, Loader2, Sheet, Sparkles, XCircle } from 'lucide-react';
import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { useDropzone } from 'react-dropzone';
import { useTranslation } from 'react-i18next';

import { isCurrencyMismatch, previewCurrencies } from '@/components/BankAccounts/importCurrency';
import { isSkippedRow, rowsToImport, transactionRows, zeroAmountRows } from '@/components/BankAccounts/importRows';
import { FONT } from '@/components/Transactions/layout';
import Button from '@/components/ui/Button';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '@/components/ui/Dialog';
import { InfoTooltip } from '@/components/ui/InfoTooltip';
import Progress from '@/components/ui/Progress';
import { BaseSelect, SelectContent, SelectGroup, SelectItem, SelectLabel, SelectTrigger, SelectValue } from '@/components/ui/shadecn/BaseSelect';
import {
    useBankSchemas,
    useBankSchemaTemplates,
    useCreateBankSchema,
    useCsvPreview,
    useSuggestSchema,
    useStartImport,
    useBankAccount,
    useBankImport,
    bankTransactionKeys,
    bankAccountKeys,
    bankImportKeys,
} from '@/hooks/queries/useBankAccounts';
import { cn } from '@/lib/utils';
import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

type WizardState = 'drop' | 'previewing' | 'preview' | 'importing' | 'done';

/** Body of the 409 the backend answers when the file cannot go into this account (see BankImportRejectedException). */
type ImportConflict = {
    code?: 'CURRENCY_MISMATCH' | 'FILE_ALREADY_IMPORTED' | 'WRONG_ACCOUNT_TYPE';
    fileCurrencies?: string[];
    accountCurrency?: string;
    accountName?: string;
    accountArchived?: boolean;
};

interface ImportWizardProps {
    accountId: number;
    onClose?: () => void;
    /** Called from the "view transactions" button on the done screen, after `onClose`. */
    onViewTransactions?: () => void;
}

/** How many rows the preview shows at first, and how many more each "load more" adds. */
const PREVIEW_PAGE = 50;

export function ImportWizard({ accountId, onClose, onViewTransactions }: ImportWizardProps) {
    const { t } = useTranslation();
    const queryClient = useQueryClient();

    const [state, setState] = useState<WizardState>('drop');
    const [file, setFile] = useState<File | null>(null);
    const [preview, setPreview] = useState<CsvPreviewResponse | null>(null);
    // schemaId is "org:123" | "tpl:sparkasse-camt-v8" | "" (not yet chosen)
    const [schemaId, setSchemaId] = useState<string>('');
    // Movements the bank has only announced are left out unless the user asks for them.
    const [includePending, setIncludePending] = useState(false);
    const [visibleRows, setVisibleRows] = useState(PREVIEW_PAGE);
    const [importId, setImportId] = useState<number | null>(null);
    // Why the last start was rejected (wrong currency, server error); shown above the import button.
    const [startError, setStartError] = useState<{ title?: string; message: string } | null>(null);

    const { data: account } = useBankAccount(accountId);
    const { data: schemas = [] } = useBankSchemas(false);
    const { data: templates = [] } = useBankSchemaTemplates();
    const previewMutation = useCsvPreview();
    const startImportMutation = useStartImport();
    const createSchemaMutation = useCreateBankSchema();
    const createdSchemaRef = useRef<number | null>(null);
    const previewTableRef = useRef<HTMLDivElement>(null);
    const schemaSelectId = useId();

    const isMt940 = preview?.fileType === 'MT940';
    const isPaypal = preview?.fileType === 'PAYPAL';
    // MT940 and PayPal files are read by the backend as they are: no CSV schema to pick.
    const needsSchema = preview != null && !isMt940 && !isPaypal;
    // A PayPal export only goes into a PayPal account, and a PayPal account takes nothing else.
    const accountIsPaypal = account?.accountType === 'PAYPAL';
    const wrongAccountType = preview != null && account != null && isPaypal !== accountIsPaypal;
    // A PayPal export the backend could not read (e.g. English column headers): nothing to import.
    const paypalUnreadable = isPaypal && (preview?.totalLines ?? 0) === 0;

    // Auto-detect schema from header columns once preview is loaded (CSV only)
    const headerColumns = needsSchema ? (preview?.headerColumns ?? null) : null;
    const { data: detection } = useSuggestSchema(accountId, headerColumns);

    // When detection result arrives and no schema is manually chosen yet, apply it
    useEffect(() => {
        if (!needsSchema || !detection || schemaId) return;
        if (detection.type === 'ORG' && detection.schemaId) {
            setSchemaId(`org:${detection.schemaId}`);
        } else if (detection.type === 'TEMPLATE' && detection.templateId) {
            setSchemaId(`tpl:${detection.templateId}`);
        }
    }, [detection, needsSchema, schemaId]);

    // Poll import progress
    // TODO: polling (and the list refresh below) lives in this component, so closing the dialog while the import still
    // runs stops it; the bank transaction lists then stay stale for up to the 5-minute staleTime. Move the watch to the
    // page hosting the wizard (KontenView) when the bank page is refactored.
    const { data: importStatus } = useBankImport(importId);
    useEffect(() => {
        if (state === 'importing' && importStatus?.status && ['COMPLETED', 'PARTIAL', 'FAILED'].includes(importStatus.status)) {
            setState('done');
            // A successful (or partial) import created new bank transactions and changed
            // account balances / import history. The transaction queries have a 5-minute
            // staleTime, so they won't refetch on their own when the user navigates to the
            // transactions list — invalidate them explicitly so the new rows show up.
            if (importStatus.status !== 'FAILED') {
                queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all });
                queryClient.invalidateQueries({ queryKey: bankAccountKeys.lists() });
                queryClient.invalidateQueries({ queryKey: bankAccountKeys.detail(accountId) });
                queryClient.invalidateQueries({ queryKey: bankImportKeys.byAccount(accountId) });
            }
        }
    }, [importStatus?.status, state, queryClient, accountId]);

    const isDetecting = state === 'preview' && needsSchema && headerColumns != null && detection == null;
    const isTemplateSelected = schemaId.startsWith('tpl:');
    const selectedSchema = isTemplateSelected ? undefined : schemas.find((s) => String(s.id) === schemaId.replace('org:', ''));
    const selectedTemplate = isTemplateSelected ? templates.find((tpl) => `tpl:${tpl.templateId}` === schemaId) : undefined;
    const selectedName = selectedSchema?.name ?? selectedTemplate?.name ?? '';
    // Currency check on the preview, so a file in the wrong currency is flagged before the user clicks "import". The
    // backend checks it again when the import starts.
    const fileCurrencies = previewCurrencies(preview, selectedSchema ?? selectedTemplate);
    const previewCurrencyMismatch = isCurrencyMismatch(fileCurrencies, account?.currency);
    const detectionSucceeded = detection != null && detection.type !== 'NONE';

    // Trigger preview automatically on drop
    const loadPreview = useCallback(
        async (f: File) => {
            setState('previewing');
            setSchemaId('');
            setIncludePending(false);
            setVisibleRows(PREVIEW_PAGE);
            createdSchemaRef.current = null;
            try {
                const result = await previewMutation.mutateAsync({ accountId, file: f });
                setPreview(result);
                setState('preview');
            } catch {
                setState('drop');
            }
        },
        [accountId, previewMutation]
    );

    const onDrop = useCallback(
        (acceptedFiles: File[]) => {
            const f = acceptedFiles[0];
            if (!f) return;
            setFile(f);
            loadPreview(f);
        },
        [loadPreview]
    );

    const { getRootProps, getInputProps, isDragActive } = useDropzone({
        onDrop,
        multiple: false,
        accept: { 'text/csv': ['.csv'], 'text/plain': ['.txt'] },
        disabled: state === 'previewing',
    });

    const handleImport = async () => {
        if (!file) return;
        if (needsSchema && !schemaId) return;
        setStartError(null);
        setState('importing');
        try {
            let resolvedSchemaId: number | undefined;
            if (needsSchema) {
                if (isTemplateSelected && selectedTemplate) {
                    if (createdSchemaRef.current) {
                        resolvedSchemaId = createdSchemaRef.current;
                    } else {
                        const created = await createSchemaMutation.mutateAsync({
                            fromTemplate: selectedTemplate.templateId,
                            data: {
                                name: selectedTemplate.name ?? selectedTemplate.templateId ?? 'Schema',
                                amountStrategy: selectedTemplate.amountStrategy ?? 'SIGNED_SINGLE_COLUMN',
                                columnMappings: (selectedTemplate.columnMappings ?? []).map((m) => ({
                                    targetField: m.targetField!,
                                    sourceColumnIndex: m.sourceColumnIndex ?? undefined,
                                    sourceColumnName: m.sourceColumnName ?? undefined,
                                    transform: m.transform ?? undefined,
                                })),
                            },
                        });
                        resolvedSchemaId = created.id!;
                        createdSchemaRef.current = resolvedSchemaId;
                    }
                } else {
                    resolvedSchemaId = Number(schemaId.replace('org:', ''));
                }
            }
            const result = await startImportMutation.mutateAsync({ accountId, file, schemaId: resolvedSchemaId, includePending });
            setImportId(result.id ?? null);
        } catch (error) {
            // The backend checks the file before queueing it; back to the preview to explain.
            setState('preview');
            const body = getErrorStatus(error) === 409 ? getErrorBody<ImportConflict>(error) : undefined;
            if (body?.code === 'CURRENCY_MISMATCH') {
                const fileCurrencies = (body.fileCurrencies ?? []).join(', ');
                setStartError({
                    title: t('bankImport.check.currencyMismatchTitle'),
                    message:
                        (body.fileCurrencies?.length ?? 0) > 1
                            ? t('bankImport.check.mixedCurrencies', { fileCurrencies })
                            : t('bankImport.check.currencyMismatch', { fileCurrencies, accountCurrency: body.accountCurrency }),
                });
            } else if (body?.code === 'WRONG_ACCOUNT_TYPE') {
                setStartError({
                    title: t('bankImport.check.wrongAccountTypeTitle'),
                    message: t(isPaypal ? 'bankImport.check.paypalFileForBankAccount' : 'bankImport.check.bankFileForPaypalAccount'),
                });
            } else if (body?.code === 'FILE_ALREADY_IMPORTED') {
                setStartError({
                    title: t('bankImport.check.alreadyImportedTitle'),
                    message: t(body.accountArchived ? 'bankImport.check.alreadyImportedArchived' : 'bankImport.check.alreadyImported', {
                        account: body.accountName,
                    }),
                });
            } else {
                setStartError({ message: t('bankImport.check.startError') });
            }
        }
    };

    // ── Drop / uploading ─────────────────────────────────────────────────────────
    if (state === 'drop' || state === 'previewing') {
        return (
            <div
                {...getRootProps()}
                className={cn(
                    'border-2 border-dashed rounded-2xl p-10 flex flex-col items-center text-center gap-4 cursor-pointer transition-all duration-150 select-none',
                    isDragActive ? 'border-primary bg-primary/5' : 'border-gray-200 hover:border-primary/40',
                    state === 'previewing' ? 'opacity-50 pointer-events-none' : ''
                )}
            >
                <input {...getInputProps()} />
                <div className="w-14 h-14 rounded-2xl bg-primary/10 text-primary grid place-items-center">
                    {state === 'previewing' ? <Loader2 className="w-7 h-7 animate-spin" /> : <Sheet className="w-7 h-7" />}
                </div>
                <div>
                    <p className="text-[17px] font-extrabold">{t('bankImport.wizard.fileDrop')}</p>
                    <p className="text-sm text-muted-foreground mt-1 max-w-sm leading-relaxed">{t('bankImport.wizard.dropSubtitle')}</p>
                </div>
                <p className="text-xs text-muted-foreground">{t('bankImport.wizard.fileDropHint')}</p>
                {previewMutation.isError && (
                    <div className="flex items-center gap-2 text-sm text-destructive bg-destructive/10 rounded-xl px-3 py-2 w-full">
                        <AlertCircle className="w-4 h-4 flex-shrink-0" />
                        {t('bankImport.wizard.previewError')}
                    </div>
                )}
            </div>
        );
    }

    // ── Preview ───────────────────────────────────────────────────────────────────
    if (state === 'preview' && preview) {
        const totalRows = transactionRows(preview, needsSchema ? (selectedSchema ?? selectedTemplate ?? {}) : undefined);
        const pendingRows = preview.pendingRows ?? 0;
        const zeroRows = zeroAmountRows(preview, selectedSchema ?? selectedTemplate);
        const importCount = rowsToImport(totalRows, { pending: pendingRows, zero: zeroRows }, includePending);

        return (
            <div className="flex flex-col gap-3 min-w-0">
                {/* Format detection banner */}
                {isMt940 ? (
                    <div className="flex items-center gap-3 bg-emerald-50 dark:bg-emerald-950/30 text-emerald-800 dark:text-emerald-300 rounded-xl px-4 py-3">
                        <Sparkles className="w-5 h-5 flex-shrink-0" />
                        <p className="text-[13.5px] font-semibold">{t('bankImport.wizard.mt940Detected', { count: totalRows })}</p>
                    </div>
                ) : paypalUnreadable ? (
                    <div className="flex items-center gap-3 bg-amber-50 dark:bg-amber-950/30 text-amber-800 dark:text-amber-300 rounded-xl px-4 py-3">
                        <AlertCircle className="w-5 h-5 flex-shrink-0" />
                        <p className="text-[13.5px] font-semibold">{t('bankImport.wizard.paypalUnreadable')}</p>
                    </div>
                ) : isPaypal ? (
                    <div className="flex items-start gap-3 bg-emerald-50 dark:bg-emerald-950/30 text-emerald-800 dark:text-emerald-300 rounded-xl px-4 py-3">
                        <Sparkles className="w-5 h-5 flex-shrink-0 mt-0.5" />
                        <div className="flex flex-col gap-0.5">
                            <p className="text-[13.5px] font-semibold">{t('bankImport.wizard.paypalDetected', { count: totalRows })}</p>
                            <p className="text-[12.5px]">{t('bankImport.wizard.paypalHint')}</p>
                        </div>
                    </div>
                ) : isDetecting ? (
                    <div className="flex items-center gap-3 bg-gray-50 dark:bg-gray-800 rounded-xl px-4 py-3 text-muted-foreground text-sm">
                        <Loader2 className="w-4 h-4 animate-spin flex-shrink-0" />
                        {t('bankImport.wizard.detecting')}
                    </div>
                ) : detection?.type !== 'NONE' && selectedName ? (
                    <div className="flex items-center gap-3 bg-emerald-50 dark:bg-emerald-950/30 text-emerald-800 dark:text-emerald-300 rounded-xl px-4 py-3">
                        <Sparkles className="w-5 h-5 flex-shrink-0" />
                        <p className="text-[13.5px] font-semibold">
                            {t('bankImport.wizard.formatDetected', {
                                schema: selectedName,
                                account: account?.name ?? '',
                                lines: totalRows,
                            })}
                        </p>
                    </div>
                ) : (
                    <div className="flex items-center gap-3 bg-amber-50 dark:bg-amber-950/30 text-amber-800 dark:text-amber-300 rounded-xl px-4 py-3">
                        <AlertCircle className="w-5 h-5 flex-shrink-0" />
                        <p className="text-[13.5px] font-semibold">{t('bankImport.wizard.noFormatDetected')}</p>
                    </div>
                )}

                {/* Schema picker — always available for CSV so a confident-but-wrong auto-detection can be overridden */}
                {needsSchema && !isDetecting ? (
                    <div className="grid gap-1.5">
                        <div className="flex items-center gap-1.5">
                            <label htmlFor={schemaSelectId} className="text-sm font-medium">
                                {detectionSucceeded ? t('bankImport.wizard.schemaLabelChange') : t('bankImport.wizard.schemaRequired')}
                            </label>
                            {detectionSucceeded && (
                                <InfoTooltip content={t('bankImport.wizard.schemaDetectedHint')} label={t('bankImport.wizard.schemaDetectedHintLabel')} />
                            )}
                        </div>
                        <BaseSelect value={schemaId} onValueChange={setSchemaId}>
                            <SelectTrigger id={schemaSelectId}>
                                <SelectValue placeholder={t('bankImport.wizard.schemaPlaceholder')} />
                            </SelectTrigger>
                            <SelectContent>
                                {schemas.length > 0 && (
                                    <SelectGroup>
                                        <SelectLabel>{t('bankImport.wizard.schemaGroupOrg')}</SelectLabel>
                                        {schemas.map((s) => (
                                            <SelectItem key={`org:${s.id}`} value={`org:${s.id}`}>
                                                {s.name}
                                            </SelectItem>
                                        ))}
                                    </SelectGroup>
                                )}
                                {templates.length > 0 && (
                                    <SelectGroup>
                                        <SelectLabel>{t('bankImport.wizard.schemaGroupTemplates')}</SelectLabel>
                                        {templates.map((tpl) => (
                                            <SelectItem key={`tpl:${tpl.templateId}`} value={`tpl:${tpl.templateId}`}>
                                                {tpl.name}
                                            </SelectItem>
                                        ))}
                                    </SelectGroup>
                                )}
                            </SelectContent>
                        </BaseSelect>
                    </div>
                ) : null}

                {/* Encoding warning */}
                {!preview.encodingValid && preview.encodingWarning && (
                    <div className="flex items-start gap-2 text-sm text-amber-700 bg-amber-50 dark:bg-amber-950/30 rounded-xl p-3">
                        <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
                        {preview.encodingWarning}
                    </div>
                )}

                {/* Sample rows table: all columns, the rows in steps of PREVIEW_PAGE, scrollable in both directions. Styled like the
                    transactions table (card, uppercase header, row lines). */}
                {preview.sampleRows &&
                    preview.sampleRows.length > 0 &&
                    (() => {
                        const columns = preview.headerColumns ?? [];
                        // CSV: sampleRows[0] is the header row duplicated, so skip it
                        const allRows = needsSchema ? preview.sampleRows.slice(1) : preview.sampleRows;
                        const dataRows = allRows.slice(0, visibleRows);
                        // PayPal: the last column tells payment, fee and transfer apart.
                        const kindColumn = isPaypal ? columns.indexOf('kind') : -1;
                        const columnCount = Math.max(columns.length, ...dataRows.map((r) => r.length));
                        const indices = Array.from({ length: columnCount }, (_, ci) => ci);
                        const skipped = dataRows.map((row) => needsSchema && isSkippedRow(row, selectedSchema ?? selectedTemplate, includePending));
                        return (
                            <div
                                ref={previewTableRef}
                                role="region"
                                aria-label={t('bankImport.wizard.previewLabel')}
                                tabIndex={0}
                                className="rounded-[var(--r-card)] border border-border-soft overflow-auto max-h-[min(340px,45dvh)] w-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
                                style={{ background: 'var(--background-secondary)', boxShadow: 'var(--shadow-sm)', fontFamily: FONT }}
                            >
                                <table className="w-max min-w-full border-collapse text-[12.5px]">
                                    <thead className="sticky top-0 z-10" style={{ background: 'var(--background-secondary)' }}>
                                        <tr>
                                            {indices.map((ci) => (
                                                <th
                                                    key={ci}
                                                    className="whitespace-nowrap border-b border-border-soft px-4 py-3 text-left text-[12px] font-bold uppercase tracking-[0.04em] text-muted-foreground"
                                                >
                                                    {columns[ci] ?? ''}
                                                </th>
                                            ))}
                                        </tr>
                                    </thead>
                                    <tbody>
                                        {dataRows.map((row, ri) => (
                                            <tr
                                                key={ri}
                                                className={cn(
                                                    'border-b border-border-soft last:border-b-0 hover:bg-[var(--surface-sunken)] transition-colors',
                                                    skipped[ri] && 'bg-[var(--surface-sunken)]'
                                                )}
                                            >
                                                {indices.map((ci) => (
                                                    <td
                                                        key={ci}
                                                        className={cn(
                                                            'max-w-[240px] truncate whitespace-nowrap px-4 py-2.5',
                                                            skipped[ri] ? 'text-muted-foreground' : 'text-foreground'
                                                        )}
                                                        title={
                                                            skipped[ri]
                                                                ? [row[ci], t('bankImport.wizard.rowSkipped')].filter(Boolean).join(' · ')
                                                                : (row[ci] ?? '')
                                                        }
                                                    >
                                                        {ci === 0 && skipped[ri] && <span className="sr-only">{t('bankImport.wizard.rowSkipped')}: </span>}
                                                        {ci === kindColumn && row[ci] ? t(`bankImport.wizard.paypalKind.${row[ci]}`) : (row[ci] ?? '')}
                                                    </td>
                                                ))}
                                            </tr>
                                        ))}
                                    </tbody>
                                </table>
                                {allRows.length > dataRows.length && (
                                    <button
                                        type="button"
                                        onClick={() => {
                                            // The last step removes this button: keep the keyboard focus in the table.
                                            if (visibleRows + PREVIEW_PAGE >= allRows.length) previewTableRef.current?.focus({ preventScroll: true });
                                            setVisibleRows((count) => count + PREVIEW_PAGE);
                                        }}
                                        className="sticky left-0 w-full cursor-pointer border-t border-border-soft px-4 py-3 text-center text-[12.5px] font-semibold text-[var(--primary)] hover:bg-[var(--surface-sunken)] transition-colors"
                                    >
                                        {t('bankImport.wizard.loadMoreRows')}
                                    </button>
                                )}
                            </div>
                        );
                    })()}

                {/* Announced but not booked yet: skipped by default, as the bank can still change them */}
                {pendingRows > 0 && (
                    <label className="flex cursor-pointer items-start gap-3 rounded-xl border border-border-soft px-4 py-3">
                        <input
                            type="checkbox"
                            checked={includePending}
                            onChange={(e) => setIncludePending(e.target.checked)}
                            className="mt-0.5 h-4 w-4 flex-shrink-0 accent-[var(--primary)]"
                        />
                        <span className="flex flex-col gap-0.5">
                            <span className="text-sm font-semibold">{t('bankImport.wizard.includePending', { count: pendingRows })}</span>
                            <span className="text-[12.5px] text-muted-foreground">{t('bankImport.wizard.includePendingHint')}</span>
                        </span>
                    </label>
                )}

                {/* The preview already shows amounts in another currency than the account */}
                {previewCurrencyMismatch && (
                    <div role="alert" className="flex items-start gap-2 text-sm text-destructive bg-destructive/10 rounded-xl p-3">
                        <XCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
                        <div className="flex flex-col gap-0.5">
                            <span className="font-semibold">{t('bankImport.check.currencyMismatchTitle')}</span>
                            <span>
                                {fileCurrencies.length > 1
                                    ? t('bankImport.check.mixedCurrencies', { fileCurrencies: fileCurrencies.join(', ') })
                                    : t('bankImport.check.currencyMismatch', { fileCurrencies: fileCurrencies[0], accountCurrency: account?.currency })}
                            </span>
                        </div>
                    </div>
                )}

                {/* The file does not fit the kind of account: PayPal export on a bank account or the other way round */}
                {wrongAccountType && (
                    <div role="alert" className="flex items-start gap-2 text-sm text-destructive bg-destructive/10 rounded-xl p-3">
                        <XCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
                        <div className="flex flex-col gap-0.5">
                            <span className="font-semibold">{t('bankImport.check.wrongAccountTypeTitle')}</span>
                            <span>{t(isPaypal ? 'bankImport.check.paypalFileForBankAccount' : 'bankImport.check.bankFileForPaypalAccount')}</span>
                        </div>
                    </div>
                )}

                {/* Why the backend refused to start the import */}
                {startError && (
                    <div role="alert" className="flex items-start gap-2 text-sm text-destructive bg-destructive/10 rounded-xl p-3">
                        <XCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
                        <div className="flex flex-col gap-0.5">
                            {startError.title && <span className="font-semibold">{startError.title}</span>}
                            <span>{startError.message}</span>
                        </div>
                    </div>
                )}

                {/* Actions */}
                <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <Button
                        variant="outline"
                        onClick={() => {
                            setState('drop');
                            setPreview(null);
                            setSchemaId('');
                            setStartError(null);
                        }}
                    >
                        {t('common.goBack')}
                    </Button>
                    <Button
                        onClick={() => handleImport()}
                        disabled={
                            (needsSchema && !schemaId) || isDetecting || previewCurrencyMismatch || wrongAccountType || paypalUnreadable || importCount === 0
                        }
                    >
                        {t('bankImport.wizard.importBtn', { count: importCount })}
                    </Button>
                </div>
            </div>
        );
    }

    // ── Importing ─────────────────────────────────────────────────────────────────
    // A spinner alongside the progress bar reads as two competing loading indicators — BankAccountDetailView shows
    // an in-progress import with the bar alone, so this mirrors that rather than layering both.
    if (state === 'importing') {
        return (
            <div className="flex flex-col items-center gap-6 py-8">
                <div className="w-full max-w-xs space-y-2">
                    <Progress value={importStatus?.progress ?? 0} className="h-2" />
                    <p className="text-center text-sm text-muted-foreground">{importStatus?.progress ?? 0}%</p>
                </div>
                <p className="font-semibold">{t('bankImport.progress.processing')}</p>
                {/* totalRows defaults to 0 on the backend until parsing finishes, not undefined — checking it directly
                    (rather than importedRows) avoids a meaningless "0 von 0" flash before the real count is known. */}
                {!!importStatus?.totalRows && (
                    <p className="text-sm text-muted-foreground">
                        {t('bankImport.progress.rows', { imported: importStatus.importedRows ?? 0, total: importStatus.totalRows })}
                    </p>
                )}
            </div>
        );
    }

    // ── Done ──────────────────────────────────────────────────────────────────────
    if (state === 'done') {
        const status = importStatus?.status;
        const isSuccess = status === 'COMPLETED';
        const isPartial = status === 'PARTIAL';
        const isFailed = status === 'FAILED';
        const skippedRows = (importStatus?.pendingRows ?? 0) + (importStatus?.zeroRows ?? 0);

        return (
            <div className="flex flex-col items-center gap-5 py-6">
                {isSuccess && <CheckCircle className="w-14 h-14 text-emerald-500" />}
                {isPartial && <AlertCircle className="w-14 h-14 text-amber-500" />}
                {isFailed && <XCircle className="w-14 h-14 text-red-500" />}

                <h3 className="text-xl font-bold text-center">
                    {isSuccess && t('bankImport.result.success')}
                    {isPartial && t('bankImport.result.partial')}
                    {isFailed && t('bankImport.result.failed')}
                </h3>

                <div className="rounded-xl border border-gray-200 dark:border-gray-700 bg-gray-50 dark:bg-gray-900 w-full max-w-xs divide-y divide-gray-100 dark:divide-gray-800">
                    <div className="flex justify-between items-center px-4 py-3 text-sm">
                        <span className="text-muted-foreground">{t('bankImport.result.imported')}</span>
                        <span className="font-semibold text-emerald-600">{importStatus?.importedRows ?? 0}</span>
                    </div>
                    <div className="flex justify-between items-center px-4 py-3 text-sm">
                        <span className="text-muted-foreground">{t('bankImport.result.duplicates')}</span>
                        <span className="font-semibold">{importStatus?.duplicateRows ?? 0}</span>
                    </div>
                    <div className="flex justify-between items-center px-4 py-3 text-sm">
                        <span className="text-muted-foreground">{t('bankImport.result.errors')}</span>
                        <span className={cn('font-semibold', importStatus?.errorRows ? 'text-red-500' : '')}>{importStatus?.errorRows ?? 0}</span>
                    </div>
                    {skippedRows > 0 && (
                        <div className="flex justify-between items-center px-4 py-3 text-sm">
                            <span className="text-muted-foreground">{t('bankImport.result.skipped')}</span>
                            <span className="font-semibold">{skippedRows}</span>
                        </div>
                    )}
                </div>

                {isFailed && importStatus?.failureReason && (
                    <div className="flex items-start gap-2 text-sm text-destructive bg-destructive/10 rounded-xl p-3 w-full max-w-xs">
                        <Info className="w-4 h-4 flex-shrink-0 mt-0.5" />
                        {importStatus.failureReason}
                    </div>
                )}

                <Button
                    onClick={() => {
                        onClose?.();
                        onViewTransactions?.();
                    }}
                >
                    {t('bankImport.result.viewTransactions')}
                </Button>
            </div>
        );
    }

    return null;
}

// ── Dialog wrapper ────────────────────────────────────────────────────────────

interface ImportWizardDialogProps {
    accountId: number | null;
    open: boolean;
    onOpenChange: (open: boolean) => void;
    /** Called with the imported account's id when the user clicks "view transactions" on the done screen. */
    onViewTransactions?: (accountId: number) => void;
}

export function ImportWizardDialog({ accountId, open, onOpenChange, onViewTransactions }: ImportWizardDialogProps) {
    const { t } = useTranslation();
    return (
        <Dialog open={open} onOpenChange={onOpenChange}>
            <DialogContent className="max-h-[90dvh] w-[90vw] max-w-4xl overflow-y-auto">
                <DialogHeader>
                    <DialogTitle>{t('bankImport.title')}</DialogTitle>
                </DialogHeader>
                {accountId != null && (
                    <ImportWizard accountId={accountId} onClose={() => onOpenChange(false)} onViewTransactions={() => onViewTransactions?.(accountId)} />
                )}
            </DialogContent>
        </Dialog>
    );
}
