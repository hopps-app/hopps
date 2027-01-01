import { DocumentDirection, DocumentResponse, ExtractionSource, DocumentUpdateRequest, TransactionResponse, TransactionUpdateRequest } from '@hopps/api-client';
import { useQueryClient } from '@tanstack/react-query';
import {
    AlertTriangle,
    Upload,
    FileText,
    X,
    Trash2,
    Check,
    RefreshCw,
    ChevronDown,
    Sparkles,
    AlertCircle,
    Loader2,
    Coins,
    ExternalLink,
    Link2,
    MessageCircle,
    Pencil,
    PencilLine,
    Search,
    ChevronRight,
    Info,
    Plus,
    Tag,
} from 'lucide-react';
import { useCallback, useState, useRef, useEffect, useMemo } from 'react';
import { useDropzone, FileRejection } from 'react-dropzone';
import { useTranslation } from 'react-i18next';
import { useNavigate, useSearchParams } from 'react-router-dom';

import CategoryGroupFields from '@/components/CategoryGroups/CategoryGroupFields';
import { buildBommelIndex, missingRequiredGroups } from '@/components/CategoryGroups/helpers';
import { LoadingState, TableEmptyState } from '@/components/common';
import { ALL_BOMMELS, BommelSelect } from '@/components/Dashboard/BommelSelect';
import { flattenBommelTree } from '@/components/Dashboard/bommelTree';
import { cacheBommelChoice, getCachedBommelId } from '@/components/InvoiceUploadForm/InvoiceUploadFormBommelSelector';
import { DocumentFilePreview } from '@/components/Receipts/DocumentFilePreview';
import { DOC_GRID, DOC_GRID_NARROW } from '@/components/Receipts/layout';
import { ReceiptsTableSkeleton } from '@/components/Receipts/ReceiptsSkeleton';
import { SplitEditor } from '@/components/Receipts/Split/SplitEditor';
import { categoryValuesOf, seedSplitParts, fromTransaction } from '@/components/Receipts/Split/splitHelpers';
import { SplitTransactionsView } from '@/components/Receipts/Split/SplitTransactionsView';
import { useSplitEditor } from '@/components/Receipts/Split/useSplitEditor';
import { BankMatchSection } from '@/components/Transactions/BankMatchSection';
import { DirectionCards, Field, errorInputCls, footerBtn, hideWhileEditingCls, inputCls, pickerFocusCls } from '@/components/Transactions/drawerParts';
import { Eyebrow } from '@/components/Transactions/Eyebrow';
import { FilterBadge } from '@/components/Transactions/FilterBadge';
import { HIDE_BOMMEL_QUERY } from '@/components/Transactions/layout';
import { Badge, type BadgeTone, StatusBadge as TxStatusBadge } from '@/components/Transactions/StatusBadge';
import { TxIcon } from '@/components/Transactions/TxIcon';
import { BulkActionBar } from '@/components/ui/BulkActionBar';
import { CloseButton } from '@/components/ui/CloseButton';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { DataTable, DataTableHeader, DataTableRow, HeaderCell, RowCheckbox } from '@/components/ui/DataTable';
import { HintTooltip } from '@/components/ui/HintTooltip';
import { InfoTooltip } from '@/components/ui/InfoTooltip';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { BaseSwitch } from '@/components/ui/shadecn/BaseSwitch';
import { SortHeader } from '@/components/ui/SortHeader';
import { StatusSegments } from '@/components/ui/StatusSegments';
import { useBankTransactionsForTransaction } from '@/hooks/queries/useBankAccounts';
import { useCategoryGroups } from '@/hooks/queries/useCategoryGroups';
import {
    useDocuments,
    useDocument,
    useUploadDocument,
    useConfirmDocument,
    useUpdateDocument,
    useDeleteDocument,
    useReanalyzeDocument,
    useReanalyzeDocuments,
    useDocumentTransactions,
    useReplaceDocumentTransactions,
    getDocumentReviewStatus,
    documentKeys,
} from '@/hooks/queries/useDocuments';
import { useCanEditBookkeeping } from '@/hooks/queries/usePermissions';
import { transactionKeys, usePrefetchTransaction, useTransaction, useUpdateTransaction, useConfirmTransaction } from '@/hooks/queries/useTransactions';
import { useCurrency } from '@/hooks/use-currency';
import { useMediaQuery } from '@/hooks/use-media-query';
import { usePageTitle } from '@/hooks/use-page-title';
import { useToast } from '@/hooks/use-toast';
import { useDocumentEvents } from '@/hooks/useDocumentEvents';
import { usePersistedState } from '@/hooks/usePersistedState';
import type { SplitPart } from '@/lib/splitParts';
import { getTransactionConfirmState } from '@/lib/transactionConfirm';
import { cn } from '@/lib/utils';
import { useBommelsStore } from '@/store/bommels/bommelsStore';
import { useStore } from '@/store/store';
import { getDuplicateDocumentId, getErrorStatus, isNetworkError } from '@/utils/errorUtils';
import { isInvalidAmount, parseAllocationAmount } from '@/utils/parseAmount';

const FONT = '"Hanken Grotesk", "Reddit Sans", sans-serif';

type ReceiptStatus = 'unreviewed' | 'confirmed';

const receiptStatus = (doc: DocumentResponse): ReceiptStatus => (doc.documentStatus === 'CONFIRMED' ? 'confirmed' : 'unreviewed');

// Status filter segments, same look as the transactions page.
const RECEIPT_STATUS_SEGMENTS: { id: ReceiptStatus; labelKey: string; color: string; tint: string }[] = [
    { id: 'unreviewed', labelKey: 'receipts.filter.unreviewed', color: 'var(--info)', tint: 'var(--info-surface)' },
    { id: 'confirmed', labelKey: 'receipts.filter.confirmed', color: 'var(--positive)', tint: 'var(--positive-surface)' },
];

// Stable marker set by the backend when the AI analysis service was unreachable (mirrors
// DocumentAnalysisService.ANALYSIS_SERVICE_UNAVAILABLE). Mapped to a localized message + notification here.
const ANALYSIS_SERVICE_UNAVAILABLE = 'ANALYSIS_SERVICE_UNAVAILABLE';

// Whether a document is a candidate for (re-)analysis: analysis previously failed, or it was never analyzed
// (uploaded with analysis skipped / no status yet). Already-analyzed (COMPLETED), in-progress (PENDING /
// ANALYZING) and confirmed documents are deliberately excluded, and it must have a file to analyze.
function canReanalyzeDocument(doc: DocumentResponse): boolean {
    if (doc.documentStatus === 'CONFIRMED' || !doc.fileName) return false;
    const failed = doc.analysisStatus === 'FAILED' || doc.documentStatus === 'FAILED';
    const notAnalyzed = doc.analysisStatus === 'SKIPPED' || doc.analysisStatus == null;
    return failed || notAnalyzed;
}

// ─── Helpers ──────────────────────────────────────────────────────────────────

function fmtDate(date: Date | string | null | undefined): string {
    if (!date) return '—';
    const d = typeof date === 'string' ? new Date(date) : date;
    return d.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

function fileIcon(contentType: string | undefined): string {
    if (!contentType) return '📄';
    if (contentType.includes('pdf')) return '📄';
    if (contentType.includes('image')) return '🖼️';
    return '📎';
}

// The bommel field's initial value: the entity's own bommel if it has one, otherwise the cached last choice. When the
// cache is empty (explicitly cleared) or unset, the field starts empty — there is deliberately no root fallback. The
// cache thus takes priority over the empty default while still letting the user clear the field afterwards.
function initialBommelId(entityBommelId?: number | null): string {
    if (entityBommelId != null) return String(entityBommelId);
    const cached = getCachedBommelId();
    return typeof cached === 'number' ? String(cached) : '';
}

// ─── Status Badge ─────────────────────────────────────────────────────────────

type ReviewStatus = ReturnType<typeof getDocumentReviewStatus>;

// Tone and hint per review status, in the colours of the transaction statuses: green is done, blue is open and waiting
// for the user (like Entwurf), gold asks the user to check the AI values, grey is still being processed. Failed and skipped both ask the user to fill in the
// values; the hint says why.
const REVIEW_STATUS_STYLE: Record<ReviewStatus, { tone: BadgeTone; labelKey: string; hintKey?: string }> = {
    pending: { tone: 'neutral', labelKey: 'receipts.status.pending' },
    analyzing: { tone: 'neutral', labelKey: 'receipts.status.analyzing' },
    ready: { tone: 'warn', labelKey: 'receipts.status.ready', hintKey: 'receipts.status.hint.ready' },
    confirmed: { tone: 'pos', labelKey: 'receipts.status.confirmed' },
    failed: { tone: 'info', labelKey: 'receipts.status.failed', hintKey: 'receipts.status.hint.failed' },
    skipped: { tone: 'info', labelKey: 'receipts.status.failed', hintKey: 'receipts.status.hint.skipped' },
};

function StatusBadge({ status }: { status: ReviewStatus }) {
    const { t } = useTranslation();
    const { tone, labelKey, hintKey } = REVIEW_STATUS_STYLE[status];
    return (
        <HintTooltip content={hintKey ? t(hintKey) : null}>
            <Badge tone={tone}>{t(labelKey)}</Badge>
        </HintTooltip>
    );
}

// ─── Review Drawer ────────────────────────────────────────────────────────────

// Exported so the Konten (bank accounts) page can reuse the exact same receipt-review / transaction-reconcile flow:
// after uploading a receipt onto a bank transaction there, the user stays on the Konten page and completes + confirms
// the transaction in this drawer instead of being navigated to the receipts page. The component is self-contained
// (driven only by the `doc` prop and the callbacks), so reusing it needs no view-level state from BelegeView.

// Input with a spinner while the AI analysis may still fill it.
function DrawerInput({
    value,
    onChange,
    loading = false,
    type = 'text',
    inputMode,
    warn = false,
    error = false,
}: {
    value: string;
    onChange: (v: string) => void;
    loading?: boolean;
    type?: string;
    inputMode?: 'decimal' | 'text';
    // Orange border for a value that is still missing, like the required fields of the split.
    warn?: boolean;
    // Red border for a value that is wrong, not just missing.
    error?: boolean;
}) {
    return (
        <div className="relative">
            <input
                type={type}
                inputMode={inputMode}
                value={value}
                onChange={(e) => onChange(e.target.value)}
                className={cn(inputCls, loading && 'pr-9', error ? errorInputCls : warn && 'border-[var(--warning)]')}
            />
            {loading && (
                <span className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-purple-700">
                    <Loader2 size={15} className="animate-spin" />
                </span>
            )}
        </div>
    );
}

// Label/value card rows, as in the transaction drawer's read view.
function InfoRows({ rows }: { rows: [string, React.ReactNode][] }) {
    return (
        <div className="rounded-[var(--r-card)] px-[18px] py-1.5" style={{ background: 'var(--background-secondary)', boxShadow: 'var(--shadow-md)' }}>
            {rows.map(([label, value]) => (
                <div key={label} className="flex items-center justify-between gap-4 border-b border-border-soft py-[13px] last:border-b-0">
                    <span className="text-[13.5px] font-semibold text-muted-foreground">{label}</span>
                    <span className="min-w-0 break-words text-right text-[14px] font-bold text-foreground">{value}</span>
                </div>
            ))}
        </div>
    );
}

// One line under the direction cards saying what the analysis did. Tone follows the list badges.
function AnalysisNotice({ tone, icon, title, hint }: { tone: 'info' | 'warn' | 'neutral'; icon: React.ReactNode; title: string; hint?: string }) {
    const colors = {
        info: { bg: 'var(--info-surface)', ink: 'var(--info)' },
        warn: { bg: 'var(--warning-surface)', ink: 'var(--warning)' },
        neutral: { bg: 'var(--surface-sunken)', ink: 'var(--muted-foreground)' },
    }[tone];
    return (
        <div className="flex items-center gap-2.5 rounded-[12px] px-3.5 py-2.5 text-[13px]" style={{ background: colors.bg, color: colors.ink }}>
            <span className="flex-shrink-0">{icon}</span>
            <span className="min-w-0 flex-1 font-bold">{title}</span>
            {hint && <InfoTooltip content={hint} label={hint} align="end" className="text-current opacity-70 hover:text-current hover:opacity-100" />}
        </div>
    );
}

// Colour of the data source badge in the "Beleg" tab: an e-invoice is exact, AI values want checking (gold, like
// "Zu prüfen"), manual entries are neutral.
const EXTRACTION_TONE: Record<ExtractionSource, BadgeTone> = { ZUGFERD: 'pos', AI: 'warn', MANUAL: 'neutral' };

// Values of the review form; compared against the loaded state to tell whether there are unsaved changes.
type ReviewForm = {
    name: string;
    amount: string;
    date: string;
    senderName: string;
    bommelId: string;
    privatelyPaid: boolean;
    direction: DocumentDirection;
    categoryValues: Record<number, string>;
};

function sameCategoryValues(a: Record<number, string>, b: Record<number, string>): boolean {
    const keys = Object.keys(a);
    return keys.length === Object.keys(b).length && keys.every((k) => a[Number(k)] === b[Number(k)]);
}

export function ReviewDrawer({
    doc: docProp,
    nextDoc,
    onNext,
    onClose,
    onDeleted,
    stacked = false,
}: {
    doc: DocumentResponse | null;
    nextDoc?: DocumentResponse | null;
    onNext?: (doc: DocumentResponse) => void;
    onClose: () => void;
    onDeleted: () => void;
    /** Opened on top of another drawer (e.g. "Kontoumsatz zuordnen"): layered above it, scrim included. */
    stacked?: boolean;
}) {
    const { format, formatInput, symbol } = useCurrency();
    const { t, i18n } = useTranslation();
    const navigate = useNavigate();
    const queryClient = useQueryClient();
    const confirmMutation = useConfirmDocument();
    // Board members and auditors only look: the form is read-only and the footer actions are gone (issue #959).
    const readOnly = !useCanEditBookkeeping();
    const updateMutation = useUpdateDocument();
    const deleteMutation = useDeleteDocument();
    const reanalyzeMutation = useReanalyzeDocument();
    const updateTransaction = useUpdateTransaction();
    const confirmTransaction = useConfirmTransaction();
    const replaceParts = useReplaceDocumentTransactions();
    const { showSuccess, showInfo, showError } = useToast();

    // Live document: polls while the AI analysis is still running so results appear automatically.
    const { data: liveDoc } = useDocument(docProp?.id);
    const doc = liveDoc ?? docProp;

    // A receipt is "confirmed" once its transaction was created. From then on the drawer is a read view; the values are
    // corrected in the transaction drawer. Read from the live document, so creating the transaction switches the open
    // drawer over right away.
    const locked = doc?.documentStatus === 'CONFIRMED';
    const linkedTransactionId = doc?.transactionId ?? undefined;
    const hasLinkedTransaction = linkedTransactionId != null;
    // Split into several transactions ("Belegsplitting"): each part has its own bommel and category values.
    const isSplitDoc = (doc?.transactionIds?.length ?? 0) > 1;
    // The form edits the split in place of the single bommel and category fields. Also on a confirmed receipt, whose
    // split is changed (or a transaction added) right here instead of in a separate view.
    const [splitting, setSplitting] = useState(false);
    // A confirmed single receipt reopened in the form ("Beleg bearbeiten"), while its transaction is still a draft.
    const [editingReceipt, setEditingReceipt] = useState(false);
    const editingForm = !locked || splitting || editingReceipt;
    const { data: savedParts } = useDocumentTransactions(doc?.id);
    // Receipts created from a bank movement already carry a (draft) transaction before they are confirmed. Their form
    // edits that transaction.
    const isBankReconcile = hasLinkedTransaction && !locked && !isSplitDoc;
    const { data: linkedTx, isLoading: linkedTxLoading } = useTransaction(linkedTransactionId ?? 0);
    const { data: linkedBankTxns = [] } = useBankTransactionsForTransaction(linkedTransactionId);
    // The form of such a receipt can only be filled once its transaction is there.
    const formLoading = isBankReconcile && linkedTxLoading;

    const [name, setName] = useState('');
    const [amount, setAmount] = useState('');
    const [date, setDate] = useState('');
    const [senderName, setSenderName] = useState('');
    const [bommelId, setBommelId] = useState('');
    const [privatelyPaid, setPrivatelyPaid] = useState(false);
    const [categoryValues, setCategoryValues] = useState<Record<number, string>>({});
    const [direction, setDirection] = useState<DocumentDirection>('INCOMING');
    const { data: categoryGroups = [] } = useCategoryGroups();
    const reviewAllBommels = useBommelsStore((s) => s.allBommels);
    const loadBommels = useBommelsStore((s) => s.loadBommels);
    const { organization } = useStore();
    // The bommels load once with the page. If that failed, e.g. while the backend restarted, opening a receipt tries again.
    useEffect(() => {
        if (docProp?.id != null && organization?.id && reviewAllBommels.length === 0) loadBommels(organization.id);
    }, [docProp?.id, organization?.id, reviewAllBommels.length, loadBommels]);
    // Without a root id the tree keeps the root bommel itself, so a receipt can be booked on the whole organization.
    const bommelItems = useMemo(() => flattenBommelTree(reviewAllBommels), [reviewAllBommels]);
    const [detailTab, setDetailTab] = useState<'transaction' | 'receipt'>('transaction');
    const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
    // The form as it was loaded (plus values the analysis filled in since). The form is "unsaved" when it differs from
    // this, so going back to the previous value clears the hint again.
    const [baseline, setBaseline] = useState<ReviewForm | null>(null);
    const [confirmDiscardOpen, setConfirmDiscardOpen] = useState(false);
    // Asks before a first split leaves part of the receipt amount unbooked.
    const [unbookedOpen, setUnbookedOpen] = useState(false);
    useEffect(() => {
        setDetailTab('transaction');
        setSplitting(false);
        setEditingReceipt(false);
    }, [docProp?.id]);

    const open = docProp !== null;
    const analysisStatus = doc?.analysisStatus;
    const isAnalyzing = analysisStatus === 'PENDING' || analysisStatus === 'ANALYZING';
    const status = doc ? getDocumentReviewStatus(doc) : 'pending';
    const serviceUnavailable = doc?.analysisError === ANALYSIS_SERVICE_UNAVAILABLE;

    // Initialize the form once per opened document (uses the list snapshot, which already holds any previously
    // extracted data for already-analyzed receipts).
    const initializedIdRef = useRef<number | null>(null);
    useEffect(() => {
        if (!docProp) {
            initializedIdRef.current = null;
            return;
        }
        if (initializedIdRef.current === docProp.id) return;

        if (hasLinkedTransaction && docProp.documentStatus !== 'CONFIRMED' && (docProp.transactionIds?.length ?? 0) <= 1) {
            // Bank-origin receipt: seed the form from its transaction; wait until it has loaded. Until then the form is
            // empty, or it would show the values of the receipt opened before.
            if (!linkedTx) {
                applyForm({
                    name: '',
                    amount: '',
                    date: '',
                    senderName: '',
                    bommelId: '',
                    privatelyPaid: false,
                    direction: docProp.direction ?? 'INCOMING',
                    categoryValues: {},
                });
                return;
            }
            initializedIdRef.current = docProp.id ?? null;
            const cv: Record<number, string> = {};
            (linkedTx.categoryValues ?? []).forEach((c) => {
                if (c.groupId != null && c.value != null) cv[c.groupId] = c.value;
            });
            applyForm({
                name: linkedTx.name ?? '',
                amount: linkedTx.total != null ? formatInput(Math.abs(Number(linkedTx.total))) : '',
                date: linkedTx.transactionTime ? new Date(linkedTx.transactionTime).toISOString().slice(0, 10) : '',
                senderName: linkedTx.senderName ?? '',
                // A freshly created draft carries no bommel, so this falls back to the shared "last used" bommel cache.
                bommelId: initialBommelId(linkedTx.bommelId),
                privatelyPaid: linkedTx.privatelyPaid ?? false,
                direction: Number(linkedTx.total ?? 0) < 0 ? 'INCOMING' : 'OUTGOING',
                categoryValues: cv,
            });
            return;
        }

        initializedIdRef.current = docProp.id ?? null;
        applyForm({
            name: docProp.name ?? '',
            amount: docProp.total != null ? formatInput(Math.abs(Number(docProp.total))) : '',
            date: docProp.transactionTime ? new Date(docProp.transactionTime).toISOString().slice(0, 10) : '',
            senderName: docProp.senderName ?? '',
            bommelId: initialBommelId(docProp.bommelId),
            privatelyPaid: docProp.privatelyPaid ?? false,
            direction: docProp.direction ?? 'INCOMING',
            categoryValues: {},
        });
    }, [docProp, hasLinkedTransaction, linkedTx, formatInput]);

    function applyForm(f: ReviewForm) {
        setName(f.name);
        setAmount(f.amount);
        setDate(f.date);
        setSenderName(f.senderName);
        setBommelId(f.bommelId);
        setPrivatelyPaid(f.privatelyPaid);
        setDirection(f.direction);
        setCategoryValues(f.categoryValues);
        setBaseline(f);
    }

    // As the AI analysis streams in, fill ONLY the fields the user has left empty. Manually entered values are kept.
    // Skipped for bank-origin receipts: there the form shows the transaction and the AI values live in the "Beleg" tab.
    useEffect(() => {
        if (hasLinkedTransaction) return;
        if (!liveDoc || liveDoc.id !== initializedIdRef.current) return;
        if (liveDoc.name) setName((p) => p || liveDoc.name!);
        if (liveDoc.total != null) setAmount((p) => p || formatInput(Math.abs(Number(liveDoc.total))));
        if (liveDoc.transactionTime) setDate((p) => p || new Date(liveDoc.transactionTime!).toISOString().slice(0, 10));
        if (liveDoc.senderName) setSenderName((p) => p || liveDoc.senderName!);
        if (liveDoc.bommelId != null) setBommelId((p) => p || String(liveDoc.bommelId));
        setBaseline((b) =>
            b
                ? {
                      ...b,
                      name: b.name || liveDoc.name || '',
                      amount: b.amount || (liveDoc.total != null ? formatInput(Math.abs(Number(liveDoc.total))) : ''),
                      date: b.date || (liveDoc.transactionTime ? new Date(liveDoc.transactionTime).toISOString().slice(0, 10) : ''),
                      senderName: b.senderName || liveDoc.senderName || '',
                      bommelId: b.bommelId || (liveDoc.bommelId != null ? String(liveDoc.bommelId) : ''),
                  }
                : b
        );
    }, [liveDoc, hasLinkedTransaction, formatInput]);

    const dirty =
        baseline != null &&
        (name !== baseline.name ||
            amount !== baseline.amount ||
            date !== baseline.date ||
            senderName !== baseline.senderName ||
            bommelId !== baseline.bommelId ||
            privatelyPaid !== baseline.privatelyPaid ||
            direction !== baseline.direction ||
            !sameCategoryValues(categoryValues, baseline.categoryValues));

    // Refresh the list once analysis finishes so the row's status/amount update too. A bank-origin draft is updated by
    // the analysis as well (tax, name), so it is reloaded with it.
    const prevAnalyzingRef = useRef(false);
    useEffect(() => {
        if (prevAnalyzingRef.current && !isAnalyzing) {
            queryClient.invalidateQueries({ queryKey: documentKeys.lists() });
            if (linkedTransactionId != null) {
                queryClient.invalidateQueries({ queryKey: transactionKeys.detail(linkedTransactionId) });
            }
        }
        prevAnalyzingRef.current = isAnalyzing;
    }, [isAnalyzing, queryClient, linkedTransactionId]);

    // The analysis replaces the bank purpose of a bank-origin draft with the receipt's name. Take that over while the
    // name field still holds the loaded value; a name the user typed meanwhile is kept.
    useEffect(() => {
        const txName = linkedTx?.name;
        if (!isBankReconcile || !baseline || !txName || txName === baseline.name) return;
        if (name === baseline.name) setName(txName);
        // As an update: when the transaction just arrived, the form was set in this same pass and `baseline` is outdated.
        setBaseline((b) => (b ? { ...b, name: txName } : b));
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [linkedTx?.name]);

    // AI-extracted values from the analysed document, shown in the "Beleg" tab.
    const aiName = liveDoc?.name ?? undefined;
    const aiTotal = liveDoc?.total != null ? Math.abs(Number(liveDoc.total)) : undefined;
    const aiAmount = aiTotal != null ? formatInput(aiTotal) : undefined;
    const aiDate = liveDoc?.transactionTime ? new Date(liveDoc.transactionTime).toISOString().slice(0, 10) : undefined;
    const aiSender = liveDoc?.senderName ?? undefined;
    const aiRecipient = liveDoc?.recipientName || undefined;
    // The extracted party matching the current direction: expense (INCOMING) → the merchant/sender, income (OUTGOING) →
    // the customer/recipient.
    const aiCounterparty = direction === 'OUTGOING' ? aiRecipient : aiSender;
    const receiptHasData = !!(aiName || aiAmount || aiDate || aiSender || aiRecipient);
    // Values count as scanned only while they still come from the analysis: saving the receipt marks it MANUAL, and from
    // then on the fields hold the user's values, not the recognized ones.
    const hasScannedValues = receiptHasData && (doc?.extractionSource === 'AI' || doc?.extractionSource === 'ZUGFERD');

    // For income the counterparty is the recipient, so the sender field is labelled "Zahlender".
    const senderLabel = direction === 'OUTGOING' ? t('receipts.review.recipient') : t('receipts.review.sender');

    // Switching direction fills the counterparty field from the party the analysis extracted for that direction. Only
    // overwrites when an extracted value exists, so a value the user typed isn't wiped.
    function handleDirectionChange(next: DocumentDirection) {
        setDirection(next);
        const extracted = next === 'OUTGOING' ? aiRecipient : aiSender;
        if (extracted) setSenderName(extracted);
    }

    function buildPayload() {
        const rawAmount = parseAllocationAmount(amount) ?? NaN;
        return new DocumentUpdateRequest({
            name: name || undefined,
            total: !isNaN(rawAmount) ? rawAmount : undefined,
            transactionDate: date || undefined,
            senderName: senderName || undefined,
            // Send 0 (not undefined) when the field is empty so a removed bommel is actually cleared server-side.
            bommelId: bommelId ? Number(bommelId) : 0,
            privatelyPaid,
            direction,
        });
    }

    // The receipt already has its transaction but is in review: when its amount differs from the receipt total (e.g. the
    // bank movement is one installment of the invoice), the deviation is shown with a way to take over the receipt total.
    const receiptTotal = doc?.total != null ? Math.abs(Number(doc.total)) : null;
    const formAmount = parseAllocationAmount(amount) ?? NaN;
    // Typed but not an amount (e.g. "4ßß"): an error that blocks saving, rather than being read as 4 or dropped.
    const amountInvalid = isInvalidAmount(amount);
    const amountDeviates = !splitting && isBankReconcile && receiptTotal != null && !isNaN(formAmount) && Math.abs(formAmount) !== receiptTotal;

    // ── Split ("Betrag auf mehrere Bommel und Kategorien aufteilen") ──
    // The parts share out the amount of the form, so changing it moves the rest part along.
    const splitTotal = isNaN(formAmount) ? 0 : Math.abs(formAmount);
    const splitEditor = useSplitEditor(splitTotal);
    // A part amount that is not a number blocks saving the split as well (it would be stored as 0).
    const splitAmountInvalid = splitting && splitEditor.perPart.some((x) => x.errors.some((e) => e.invalid));
    const splitDirty = splitting && splitEditor.dirty;
    // Parts with an id update their existing transaction, the others are created. Only a first split "creates"; editing
    // a saved one confirms it and names how many transactions are added.
    const newSplitParts = splitEditor.parts.filter((p) => p.id == null).length;
    const splitConfirmLabel =
        newSplitParts === splitEditor.parts.length
            ? newSplitParts > 1
                ? t('receipts.split.createMany', { n: newSplitParts })
                : t('receipts.split.createOne')
            : newSplitParts === 0
              ? t('receipts.split.confirmSplit')
              : t('receipts.split.confirmSplitNew', { count: newSplitParts });

    function startSplit() {
        splitEditor.seed(seedSplitParts(savedParts ?? [], splitTotal, { bommelId: bommelId ? Number(bommelId) : null, categoryValues }));
        setSplitting(true);
        setDetailTab('transaction');
    }

    // A split still in review opens right in the split. Seeded once per receipt, so saving keeps what is on screen.
    const splitSeededRef = useRef<number | null>(null);
    // Opening a receipt (also the same one again, which resets the form to the single booking) seeds its split anew.
    useEffect(() => {
        splitSeededRef.current = null;
    }, [docProp?.id]);
    useEffect(() => {
        if (doc?.id == null || locked || !isSplitDoc || !savedParts || savedParts.length < 2) return;
        if (splitSeededRef.current === doc.id) return;
        splitSeededRef.current = doc.id;
        splitEditor.seed(savedParts.map(fromTransaction));
        setSplitting(true);
        // splitEditor.seed is a new function on every render; the guard above keeps this to once per receipt.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [doc?.id, locked, isSplitDoc, savedParts]);

    // Back to a single booking: the first part's bommel and values go back into the form. On a confirmed receipt this
    // simply leaves the split without saving.
    function cancelSplit() {
        leaveSplit(splitEditor.parts[0]);
    }

    // Back to a single booking with the given part's bommel and values in the form, e.g. the one left after removing
    // the others.
    function leaveSplit(part: SplitPart | undefined) {
        if (!locked && part) {
            setBommelId(part.bommelId != null ? String(part.bommelId) : '');
            setCategoryValues(part.categoryValues);
        }
        setSplitting(false);
    }

    // Saves the receipt header and the parts. A draft keeps the receipt in review; "create" confirms it, and the drawer
    // then shows the transactions so they can be linked to their bank movements.
    async function saveSplit(confirmDocument: boolean, unbookedAccepted = false) {
        if (!doc?.id) return;
        if (confirmDocument && splitEditor.blocked) {
            splitEditor.markAttempted();
            return;
        }
        // An unassigned rest is allowed (it stays unbooked), but easy to mistake for an error. Asked once, when the receipt
        // is confirmed for the first time; re-confirming an already confirmed split does not ask again.
        if (confirmDocument && !locked && !unbookedAccepted && splitEditor.sum.unassigned > 0) {
            setUnbookedOpen(true);
            return;
        }
        const saved: ReviewForm = { name, amount, date, senderName, bommelId, privatelyPaid, direction, categoryValues };
        const firstBommel = splitEditor.parts[0]?.bommelId ?? null;
        let result: TransactionResponse[];
        try {
            await updateMutation.mutateAsync(Object.assign(buildPayload(), { id: doc.id, bommelId: firstBommel ?? 0 }));
            result = await replaceParts.mutateAsync({ id: doc.id, parts: splitEditor.payloads(), confirmDocument });
        } catch {
            // Shown by the global mutation error handler.
            return;
        }
        setBaseline(saved);
        if (confirmDocument) {
            showSuccess(result.length > 1 ? t('receipts.split.toast.created', { n: result.length }) : t('receipts.toast.transactionCreated'));
            setSplitting(false);
            setDetailTab('transaction');
        } else if (result.length <= 1) {
            // Saved down to one transaction: back to the single booking, like a receipt that was never split.
            leaveSplit(splitEditor.parts[0]);
            showSuccess(t('receipts.toast.saved'));
        } else {
            // New parts have ids now: continue from what was saved, so saving again updates them instead of adding.
            splitEditor.seed(result.map(fromTransaction));
            showSuccess(locked ? t('receipts.split.toast.draftReopened') : t('receipts.split.toast.draftSaved'));
        }
    }

    // For a bank-origin receipt the values are written onto the EXISTING transaction (signed by direction).
    function buildTransactionPayload() {
        const rawAmount = parseAllocationAmount(amount) ?? NaN;
        const signed = isNaN(rawAmount) ? undefined : direction === 'OUTGOING' ? Math.abs(rawAmount) : -Math.abs(rawAmount);
        return new TransactionUpdateRequest({
            name: name || undefined,
            total: signed,
            transactionDate: date || undefined,
            senderName: senderName || undefined,
            bommelId: bommelId ? Number(bommelId) : 0,
            privatelyPaid,
            categoryValues,
        });
    }

    // Save the values without confirming. The drawer stays open; only the close button closes it. The saved values become
    // the new reference, so the "unsaved" hint goes away.
    async function handleSave() {
        if (!doc?.id) return;
        const saved: ReviewForm = { name, amount, date, senderName, bommelId, privatelyPaid, direction, categoryValues };
        try {
            if (isBankReconcile && linkedTransactionId) {
                await updateTransaction.mutateAsync({ id: linkedTransactionId, data: buildTransactionPayload() });
                setBaseline(saved);
            } else {
                // Attach the id onto the DocumentUpdateRequest instance (a spread would drop the class shape).
                await updateMutation.mutateAsync(Object.assign(buildPayload(), { id: doc.id }));
                setBaseline(saved);
            }
            showSuccess(t('receipts.toast.saved'));
        } catch {
            // Shown by the global mutation error handler.
        }
    }

    // Confirm the receipt: creates the (draft) transaction from it, or for a bank-origin receipt keeps the existing one.
    // The drawer stays open; the live document now is CONFIRMED, so it switches to the read view where bank movements
    // can be linked.
    async function handleCreateTransaction() {
        if (!doc?.id) return;
        // Required category groups of the chosen bommel must be filled before the transaction is created.
        if (formMissingGroups.length > 0) {
            showError(t('categoryGroups.fields.missing', { groups: formMissingGroups.map((g) => g.name).join(', ') }));
            return;
        }
        try {
            if (isBankReconcile && linkedTransactionId) {
                // The receipt keeps its own total: a transaction may book less than the receipt (e.g. one installment).
                await updateTransaction.mutateAsync({ id: linkedTransactionId, data: buildTransactionPayload() });
                await confirmMutation.mutateAsync({ id: doc.id, categoryValues });
                showSuccess(t('receipts.toast.receiptConfirmed'));
            } else {
                await updateMutation.mutateAsync(Object.assign(buildPayload(), { id: doc.id }));
                await confirmMutation.mutateAsync({ id: doc.id, categoryValues });
                showSuccess(t('receipts.toast.transactionCreated'));
            }
        } catch {
            // Shown by the global mutation error handler.
            return;
        }
        setDetailTab('transaction');
    }

    // "Beleg bearbeiten": the form again, with the receipt's header and the bommel and category values of its transaction
    // (they may have been changed there since). Mirrors "Aufteilung bearbeiten" for a split receipt.
    function startEditReceipt() {
        if (!doc) return;
        applyForm({
            name: doc.name ?? '',
            amount: doc.total != null ? formatInput(Math.abs(Number(doc.total))) : '',
            date: doc.transactionTime ? new Date(doc.transactionTime).toISOString().slice(0, 10) : '',
            senderName: doc.senderName ?? '',
            bommelId: linkedTx?.bommelId != null ? String(linkedTx.bommelId) : doc.bommelId != null ? String(doc.bommelId) : '',
            privatelyPaid: doc.privatelyPaid ?? false,
            direction: doc.direction ?? 'INCOMING',
            categoryValues: linkedTx ? categoryValuesOf(linkedTx) : {},
        });
        setEditingReceipt(true);
        setDetailTab('transaction');
    }

    function cancelEditReceipt() {
        if (baseline) applyForm(baseline);
        setEditingReceipt(false);
    }

    // Saves the receipt and writes the same values onto its transaction, receipt first: the transaction then agrees with
    // the new receipt amount, so the receipt stays confirmed. Required category groups must be filled, as when creating.
    async function saveEditReceipt() {
        if (!doc?.id) return;
        if (formMissingGroups.length > 0) {
            showError(t('categoryGroups.fields.missing', { groups: formMissingGroups.map((g) => g.name).join(', ') }));
            return;
        }
        const saved: ReviewForm = { name, amount, date, senderName, bommelId, privatelyPaid, direction, categoryValues };
        try {
            await updateMutation.mutateAsync(Object.assign(buildPayload(), { id: doc.id }));
            if (linkedTransactionId) {
                await updateTransaction.mutateAsync({ id: linkedTransactionId, data: buildTransactionPayload() });
            }
        } catch {
            // Shown by the global mutation error handler.
            return;
        }
        setBaseline(saved);
        setEditingReceipt(false);
        showSuccess(t('receipts.toast.saved'));
    }

    // Confirm the linked draft transaction from the read view (same rule as in the transaction drawer).
    async function handleConfirmTransaction() {
        if (!linkedTransactionId) return;
        try {
            await confirmTransaction.mutateAsync(linkedTransactionId);
            showSuccess(t('transactions.toast.confirmed'));
        } catch {
            // Shown by the global mutation error handler.
        }
    }

    async function handleDelete() {
        if (!doc?.id) return;
        try {
            await deleteMutation.mutateAsync(doc.id);
        } catch {
            // Shown by the global mutation error handler.
            setConfirmDeleteOpen(false);
            return;
        }
        showSuccess(t('receipts.toast.deleted'));
        setConfirmDeleteOpen(false);
        onDeleted();
        onClose();
    }

    // Closing with unsaved edits asks first.
    function tryClose() {
        if ((dirty || splitDirty) && editingForm) setConfirmDiscardOpen(true);
        else onClose();
    }

    // Required category groups of the form's bommel that still have no value; they block "Transaktion erstellen".
    const formMissingGroups = missingRequiredGroups(categoryGroups, bommelId ? Number(bommelId) : null, buildBommelIndex(reviewAllBommels), categoryValues);

    const busy =
        formLoading ||
        updateMutation.isPending ||
        confirmMutation.isPending ||
        updateTransaction.isPending ||
        confirmTransaction.isPending ||
        replaceParts.isPending;

    // Whether the linked draft transaction may be confirmed from the read view: its saved values complete, the amount
    // exactly covered by the linked bank movements, and required category groups filled.
    const txConfirmState = getTransactionConfirmState(
        {
            amount: linkedTx?.total != null ? Number(linkedTx.total) : null,
            date: linkedTx?.transactionTime ? new Date(linkedTx.transactionTime).toISOString().slice(0, 10) : null,
            counterparty: linkedTx?.senderName || null,
            name: linkedTx?.name || null,
            bommelId: linkedTx?.bommelId ?? null,
        },
        linkedBankTxns
    );
    const txMissingGroups = missingRequiredGroups(
        categoryGroups,
        linkedTx?.bommelId ?? null,
        buildBommelIndex(reviewAllBommels),
        Object.fromEntries(
            (linkedTx?.categoryValues ?? []).filter((c) => c.groupId != null && c.value != null).map((c) => [c.groupId as number, c.value as string])
        )
    );
    const canConfirmTx = txConfirmState.canConfirm && txMissingGroups.length === 0;
    // All transactions of the receipt are confirmed: nothing is left to do here, so the review can move on.
    const receiptBooked = (savedParts?.length ?? 0) > 0 ? (savedParts ?? []).every((p) => p.status === 'CONFIRMED') : linkedTx?.status === 'CONFIRMED';
    // A split can be changed as long as none of its transactions is confirmed.
    const canEditSplit = (savedParts?.length ?? 0) > 0 && (savedParts ?? []).every((p) => p.status !== 'CONFIRMED');
    // What is missing, then where to fill it in: the fields belong to the transaction (the card above opens it); the bank
    // coverage is linked further down, so the hint only shows when a field is missing.
    const txMissingFields = txConfirmState.missing.some((m) => m !== 'coverage') || txMissingGroups.length > 0;
    const txConfirmBlockers = canConfirmTx ? null : (
        <>
            <span className="font-bold">{t('transactions.confirmBlockers.title')}</span>
            <span className="mt-0.5 block">
                {[...txConfirmState.missing.map((m) => t(`transactions.confirmBlockers.${m}`)), ...txMissingGroups.map((g) => g.name)].join(', ')}
            </span>
            {txMissingFields && <span className="mt-1.5 block">{t('transactions.confirmBlockers.fixInTransaction')}</span>}
        </>
    );

    // Read view: the receipt's own values (what was reviewed), signed by direction.
    const docAmount = doc?.total != null ? Math.abs(Number(doc.total)) : null;
    const docIncome = doc?.direction === 'OUTGOING';
    const bommelName = doc?.bommelId != null ? reviewAllBommels.find((b) => b.id === doc.bommelId)?.name : undefined;
    const masterRows: [string, React.ReactNode][] = doc
        ? [
              [
                  t('receipts.review.amount'),
                  <span key="amount" className="tabular-nums font-extrabold" style={{ color: docIncome ? 'var(--positive)' : 'var(--negative)' }}>
                      {docAmount != null ? `${docIncome ? '+' : '–'} ${format(docAmount)}` : '—'}
                  </span>,
              ],
              ...(doc.totalTax != null
                  ? [
                        [
                            t('receipts.review.tax'),
                            <span key="tax" className="tabular-nums">
                                {format(Number(doc.totalTax))}
                            </span>,
                        ] as [string, React.ReactNode],
                    ]
                  : []),
              [t('receipts.review.receiptDate'), fmtDate(doc.transactionTime)],
              [docIncome ? t('receipts.review.recipient') : t('receipts.review.sender'), doc.senderName || '—'],
              ...(isSplitDoc ? [] : [[t('receipts.review.bommel'), bommelName ?? '—'] as [string, React.ReactNode]]),
              ...(isSplitDoc ? [] : (linkedTx?.categoryValues ?? []))
                  .filter((c) => c.value)
                  .map((c): [string, React.ReactNode] => [
                      categoryGroups.find((g) => g.id === c.groupId)?.name ?? t('categoryGroups.fields.eyebrow'),
                      c.value ?? '—',
                  ]),
              [t('receipts.review.privatelyPaid'), doc.privatelyPaid ? t('transactions.detail.yes') : t('transactions.detail.no')],
          ]
        : [];

    // "Beleg" tab: facts about the file.
    const fileExt = doc?.fileName?.split('.').pop()?.toUpperCase();
    const fileRows: [string, React.ReactNode][] = doc
        ? [
              [t('receipts.review.fileName'), doc.fileName || '—'],
              [t('receipts.review.fileType'), fileExt || '—'],
              [t('receipts.review.fileSize'), doc.fileSize ? fmtFileSize(doc.fileSize, i18n.language) : '—'],
              [t('receipts.review.uploadedAt'), fmtDate(doc.createdAt)],
              ...(doc.uploadedBy
                  ? [
                        [
                            t('receipts.review.uploadedBy'),
                            doc.uploadChannel === 'UPLOAD_LINK' || doc.uploadChannel === 'WHATSAPP' ? (
                                <span key="uploadedBy" className="inline-flex flex-wrap items-center justify-end gap-1.5">
                                    {doc.uploadedBy}
                                    <Badge tone="purple">
                                        {doc.uploadChannel === 'WHATSAPP' ? t('receipts.whatsapp.badge') : t('receipts.uploadLink.badge')}
                                    </Badge>
                                </span>
                            ) : (
                                doc.uploadedBy
                            ),
                        ] as [string, React.ReactNode],
                    ]
                  : []),
              ...(doc.uploaderComment ? [[t('receipts.uploadLink.comment'), doc.uploaderComment] as [string, React.ReactNode]] : []),
              [t('receipts.review.documentNumber'), doc.legalDocumentId || '—'],
              [
                  t('receipts.review.extraction'),
                  <Badge key="source" tone={doc.extractionSource ? EXTRACTION_TONE[doc.extractionSource] : 'neutral'}>
                      {t(`receipts.review.extractionSource.${doc.extractionSource ?? 'NONE'}`)}
                  </Badge>,
              ],
          ]
        : [];

    const canReanalyze = !locked && !splitting && (status === 'failed' || status === 'ready' || status === 'skipped');

    // The split rows need more room than the single fields.
    const drawerWidth = splitting ? 'min(600px, 94vw)' : 'var(--drawer-w)';

    return (
        <>
            <div
                className={cn(
                    'fixed inset-0 bg-black/25 transition-opacity duration-300',
                    stacked ? 'z-50' : 'z-40',
                    open ? 'opacity-100' : 'opacity-0 pointer-events-none'
                )}
                onClick={tryClose}
            />
            {/* Large file preview to the left of the detail drawer (desktop only). pointer-events-none on the wrapper so
                clicks on the surrounding area fall through to the scrim and close the drawer. */}
            <div
                className={cn(
                    'hidden lg:flex fixed top-0 bottom-0 left-0 z-50 p-4 pointer-events-none transition-transform duration-300 ease-out',
                    open ? 'translate-x-0' : '-translate-x-full'
                )}
                style={{ right: drawerWidth, fontFamily: FONT }}
            >
                {doc && <DocumentFilePreview doc={doc} />}
            </div>
            <div
                className={cn(
                    'fixed top-0 right-0 h-full z-50 flex flex-col transition-transform duration-300 ease-out',
                    open ? 'translate-x-0' : 'translate-x-full'
                )}
                style={{ width: drawerWidth, maxWidth: '94vw', background: 'var(--drawer-bg)', boxShadow: 'var(--shadow-lg)', fontFamily: FONT }}
            >
                {/* Header: eyebrow + file name, unsaved hint, close */}
                <div className="flex items-center justify-between gap-3 border-b border-border-soft px-6 py-5" style={{ background: 'var(--drawer-bg)' }}>
                    <div className="min-w-0">
                        <Eyebrow>
                            {splitting
                                ? t('receipts.split.eyebrowEdit')
                                : editingReceipt
                                  ? t('receipts.review.editReceipt')
                                  : locked
                                    ? t('receipts.review.eyebrowView')
                                    : t('receipts.review.title')}
                        </Eyebrow>
                        {doc && <h2 className="mt-1 truncate text-[19px] font-extrabold text-foreground">{doc.fileName}</h2>}
                    </div>
                    <div className="flex flex-shrink-0 items-center gap-2.5">
                        {(dirty || splitDirty) && editingForm && (
                            <span className="text-[11.5px] font-bold text-[var(--warning)]">{t('receipts.review.unsaved')}</span>
                        )}
                        <CloseButton onClick={tryClose} />
                    </div>
                </div>

                {!doc ? (
                    <div className="flex flex-1 items-center justify-center">
                        <LoadingState />
                    </div>
                ) : (
                    <>
                        <div className="flex-1 overflow-y-auto p-6">
                            {/* Tabs: the transaction data (form or read view) and facts about the receipt file */}
                            <div className="mb-5 flex gap-0.5 rounded-xl p-1" style={{ background: 'var(--surface-track)' }}>
                                {(['transaction', 'receipt'] as const).map((tabKey) => (
                                    <button
                                        key={tabKey}
                                        type="button"
                                        onClick={() => setDetailTab(tabKey)}
                                        className={cn(
                                            'flex-1 rounded-[var(--btn-radius)] px-3 py-1.5 text-[13.5px] font-bold transition-colors',
                                            detailTab === tabKey
                                                ? 'bg-[var(--background-secondary)] text-foreground shadow-sm'
                                                : 'text-muted-foreground hover:text-foreground'
                                        )}
                                    >
                                        {tabKey === 'receipt'
                                            ? t('receipts.review.tabReceipt')
                                            : isSplitDoc
                                              ? t('receipts.split.tabTransactions')
                                              : t('receipts.review.tabTransaction')}
                                    </button>
                                ))}
                            </div>

                            <fieldset disabled={readOnly} className="m-0 min-w-0 border-0 p-0">
                                {detailTab === 'transaction' && editingForm && (
                                    <div className="flex flex-col gap-4">
                                        {/* What the analysis did, in one line; details in the tooltip. */}
                                        {isAnalyzing && (
                                            <AnalysisNotice
                                                tone="neutral"
                                                icon={<Loader2 size={15} className="animate-spin" />}
                                                title={t('receipts.review.analyzing')}
                                                hint={t('receipts.review.analyzingHint')}
                                            />
                                        )}
                                        {status === 'ready' && (
                                            <AnalysisNotice
                                                tone="warn"
                                                icon={<Sparkles size={15} />}
                                                title={t('receipts.review.completed')}
                                                hint={t('receipts.review.completedHint')}
                                            />
                                        )}
                                        {(status === 'failed' || status === 'skipped') && (
                                            <AnalysisNotice
                                                tone="info"
                                                icon={<PencilLine size={15} />}
                                                title={
                                                    status === 'skipped'
                                                        ? t('receipts.status.failed')
                                                        : serviceUnavailable
                                                          ? t('receipts.review.serviceUnavailableTitle')
                                                          : t('receipts.review.failedTitle')
                                                }
                                                hint={
                                                    status === 'skipped'
                                                        ? t('receipts.status.hint.skipped')
                                                        : serviceUnavailable
                                                          ? t('receipts.review.serviceUnavailableHint')
                                                          : doc.analysisError || t('receipts.review.failedHint')
                                                }
                                            />
                                        )}
                                        {amountDeviates ? (
                                            <div
                                                role="note"
                                                className="flex flex-col gap-2 rounded-[12px] px-3.5 py-2.5 text-[13px] leading-snug"
                                                style={{ background: 'var(--warning-surface)', color: 'var(--warning)' }}
                                            >
                                                <span className="flex items-start gap-2.5">
                                                    <AlertTriangle size={15} className="mt-0.5 flex-shrink-0" />
                                                    <span className="font-semibold">
                                                        {t('receipts.review.amountDeviates', {
                                                            transaction: format(Math.abs(formAmount)),
                                                            receipt: format(receiptTotal ?? 0),
                                                        })}
                                                    </span>
                                                </span>
                                                <button
                                                    type="button"
                                                    onClick={() => setAmount(String(receiptTotal))}
                                                    className="ml-[25px] self-start text-[13px] font-bold underline underline-offset-2 hover:opacity-80"
                                                >
                                                    {t('receipts.review.useReceiptAmount', { amount: format(receiptTotal ?? 0) })}
                                                </button>
                                            </div>
                                        ) : (
                                            isBankReconcile &&
                                            !splitting && (
                                                <AnalysisNotice
                                                    tone="neutral"
                                                    icon={<Link2 size={15} />}
                                                    title={t('receipts.review.bankReconcileTitle')}
                                                    hint={t('receipts.review.bankReconcileHint')}
                                                />
                                            )
                                        )}

                                        <DirectionCards
                                            value={direction === 'OUTGOING' ? 'income' : 'expense'}
                                            onChange={(id) => handleDirectionChange(id === 'income' ? 'OUTGOING' : 'INCOMING')}
                                            labels={{ expense: t('receipts.direction.incoming'), income: t('receipts.direction.outgoing') }}
                                            hints={{ expense: t('receipts.direction.incomingHint'), income: t('receipts.direction.outgoingHint') }}
                                            ariaLabel={t('receipts.direction.label')}
                                        />
                                        <Field label={senderLabel}>
                                            <DrawerInput value={senderName} onChange={setSenderName} loading={formLoading || (isAnalyzing && !senderName)} />
                                        </Field>
                                        <Field label={t('receipts.review.name')}>
                                            <DrawerInput value={name} onChange={setName} loading={formLoading || (isAnalyzing && !name)} />
                                        </Field>
                                        <div className="grid grid-cols-2 gap-3.5">
                                            <Field label={`${t('receipts.review.amount')} (${symbol})`}>
                                                <div className="group/field contents">
                                                    <DrawerInput
                                                        value={amount}
                                                        onChange={setAmount}
                                                        inputMode="decimal"
                                                        loading={formLoading || (isAnalyzing && !amount)}
                                                        warn={splitting && !splitEditor.hasTotal}
                                                        error={amountInvalid}
                                                    />
                                                    {/* The split shares out this amount, so it is needed before parts can be created. */}
                                                    {amountInvalid && (
                                                        <span className="text-[12px] font-semibold text-[var(--negative)]">
                                                            {t('receipts.split.amountInvalid')}
                                                        </span>
                                                    )}
                                                    {!amountInvalid && splitting && !splitEditor.hasTotal && (
                                                        <span className={cn('text-[12px] font-semibold text-[var(--warning)]', hideWhileEditingCls)}>
                                                            {t('receipts.split.amountRequired')}
                                                        </span>
                                                    )}
                                                </div>
                                            </Field>
                                            <Field label={t('receipts.review.date')}>
                                                <DrawerInput value={date} onChange={setDate} type="date" loading={formLoading || (isAnalyzing && !date)} />
                                            </Field>
                                        </div>
                                        {/* Privately paid: a side option, kept quiet. */}
                                        <div className="-mt-1 flex items-center gap-2.5 px-0.5">
                                            <BaseSwitch id="receipt-privately-paid" checked={privatelyPaid} onCheckedChange={setPrivatelyPaid} />
                                            <label
                                                htmlFor="receipt-privately-paid"
                                                className="cursor-pointer text-[12.5px] font-semibold text-muted-foreground"
                                            >
                                                {t('receipts.review.privatelyPaid')}
                                            </label>
                                        </div>

                                        {/* Not saved as a split yet: down to one part it goes back to the single booking right away.
                                        A saved split first has to drop the removed transactions, so that happens on save. */}
                                        {splitting ? (
                                            <SplitEditor
                                                editor={splitEditor}
                                                total={splitTotal}
                                                onCancel={!isSplitDoc && !locked ? cancelSplit : undefined}
                                                onSinglePart={!isSplitDoc && !locked ? leaveSplit : undefined}
                                            />
                                        ) : (
                                            <>
                                                {/* Where the amount belongs: the bommel and, right below it, the category groups that apply
                                                to it (filtered by the chosen bommel). Required groups must be filled before the receipt
                                                can be confirmed. For a receipt without transaction the values are sent along when it
                                                is confirmed. */}
                                                <div className="flex flex-col gap-2.5 border-t border-border-soft pt-4">
                                                    <Eyebrow icon={<Tag size={14} />}>{t('receipts.review.assignment')}</Eyebrow>
                                                    <div className="flex flex-col gap-3.5">
                                                        <BommelSelect
                                                            items={bommelItems}
                                                            value={bommelId ? Number(bommelId) : ALL_BOMMELS}
                                                            emptyLabel={t('invoiceUpload.selectBommel')}
                                                            onChange={(next) => {
                                                                const id = next === ALL_BOMMELS ? null : Number(next);
                                                                // Remember the choice for the next receipt, like the upload form does.
                                                                cacheBommelChoice(id);
                                                                setBommelId(id ? String(id) : '');
                                                            }}
                                                            triggerClassName={cn(
                                                                'sm:w-full rounded-xl border-border-soft shadow-none hover:shadow-none',
                                                                pickerFocusCls
                                                            )}
                                                            matchTriggerWidth
                                                        />
                                                        <CategoryGroupFields
                                                            inline
                                                            bommelId={bommelId ? Number(bommelId) : null}
                                                            values={categoryValues}
                                                            onChange={(groupId, value) => {
                                                                setCategoryValues((prev) => {
                                                                    const next = { ...prev };
                                                                    if (value == null || value === '') delete next[groupId];
                                                                    else next[groupId] = value;
                                                                    return next;
                                                                });
                                                            }}
                                                        />
                                                    </div>
                                                </div>

                                                {/* Several bommels/categories on one receipt: the split takes the place of the fields above.
                                                Not while editing a confirmed receipt; its read view offers "Weitere Transaktion hinzufügen". */}
                                                {!editingReceipt && (
                                                    <button
                                                        type="button"
                                                        onClick={startSplit}
                                                        disabled={busy}
                                                        className="inline-flex items-center gap-1.5 self-start text-[13px] font-bold text-purple-700 transition-colors hover:text-purple-900 disabled:opacity-50"
                                                    >
                                                        <Plus size={15} />
                                                        {t('receipts.split.link')}
                                                    </button>
                                                )}
                                            </>
                                        )}

                                        {/* Bank matching. Needs a transaction; a privately paid receipt has no bank movement. */}
                                        {!privatelyPaid &&
                                            (isBankReconcile && !splitting && linkedTx ? (
                                                <BankMatchSection tx={linkedTx} className="mt-2 border-t border-border-soft pt-6" />
                                            ) : (
                                                <div className="mt-2 border-t border-border-soft pt-6">
                                                    <Eyebrow icon={<Link2 size={14} />} className="mb-[11px]">
                                                        {t('receipts.review.paymentMatching')}
                                                    </Eyebrow>
                                                    <div
                                                        className="flex items-start gap-3 rounded-[var(--r-card)] border px-4 py-3.5"
                                                        style={{
                                                            background: 'var(--info-surface)',
                                                            borderColor: 'color-mix(in oklch, var(--info) 25%, transparent)',
                                                        }}
                                                    >
                                                        <Info size={18} className="mt-px flex-shrink-0 text-[var(--info)]" />
                                                        <p className="text-[13.5px] font-semibold leading-snug text-[var(--info)]">
                                                            {splitting ? t('receipts.split.linkLater') : t('receipts.review.linkAfterCreate')}
                                                        </p>
                                                    </div>
                                                </div>
                                            ))}
                                    </div>
                                )}

                                {detailTab === 'transaction' && locked && !splitting && !editingReceipt && (
                                    <div className="flex flex-col gap-6">
                                        {/* Head: direction tile, name, upload date */}
                                        <div className="flex items-center gap-3.5">
                                            <TxIcon size={44} incoming={docIncome} />
                                            <div className="min-w-0">
                                                <div className="truncate text-[16px] font-extrabold text-foreground">
                                                    {doc.name || doc.senderName || doc.fileName}
                                                </div>
                                                <div className="mt-0.5 text-[12.5px] text-muted-foreground tabular-nums">
                                                    {t('receipts.review.uploadedOn', { date: fmtDate(doc.createdAt) })}
                                                </div>
                                            </div>
                                        </div>

                                        <div>
                                            <Eyebrow className="mb-[11px]">{t('receipts.review.masterData')}</Eyebrow>
                                            <InfoRows rows={masterRows} />
                                        </div>

                                        {isSplitDoc ? (
                                            savedParts && savedParts.length > 1 ? (
                                                <SplitTransactionsView parts={savedParts} receiptTotal={docAmount ?? 0} />
                                            ) : (
                                                <LoadingState className="py-4" />
                                            )
                                        ) : (
                                            <>
                                                {/* The transaction created from this receipt */}
                                                <div>
                                                    <Eyebrow icon={<Coins size={14} />} className="mb-[11px]">
                                                        {t('receipts.review.createdTransaction')}
                                                    </Eyebrow>
                                                    {linkedTx ? (
                                                        <button
                                                            type="button"
                                                            onClick={() => navigate(`/transactions?id=${linkedTx.id}`)}
                                                            className="flex w-full items-center gap-[13px] rounded-[var(--r-card)] px-4 py-3.5 text-left transition-shadow hover:ring-1 hover:ring-purple-300"
                                                            style={{ background: 'var(--background-secondary)', boxShadow: 'var(--shadow-md)' }}
                                                        >
                                                            <TxIcon size={40} incoming={Number(linkedTx.total ?? 0) >= 0} />
                                                            <span className="min-w-0 flex-1">
                                                                <span className="flex items-center gap-2">
                                                                    <span className="truncate text-[14.5px] font-extrabold text-foreground">
                                                                        {linkedTx.name || '—'}
                                                                    </span>
                                                                    <TxStatusBadge tx={linkedTx} />
                                                                </span>
                                                                <span className="mt-0.5 block truncate text-[12.5px] text-muted-foreground">
                                                                    {[linkedTx.senderName, fmtDate(linkedTx.transactionTime)].filter(Boolean).join(' · ')}
                                                                </span>
                                                            </span>
                                                            <span
                                                                className="flex-shrink-0 text-[15px] font-extrabold tabular-nums"
                                                                style={{ color: Number(linkedTx.total ?? 0) >= 0 ? 'var(--positive)' : 'var(--foreground)' }}
                                                            >
                                                                {Number(linkedTx.total ?? 0) >= 0 ? '+ ' : '– '}
                                                                {format(Math.abs(Number(linkedTx.total ?? 0)))}
                                                            </span>
                                                            <ChevronRight size={17} className="flex-shrink-0 text-[var(--ink-faint)]" />
                                                        </button>
                                                    ) : hasLinkedTransaction ? (
                                                        <LoadingState className="py-4" />
                                                    ) : (
                                                        <div
                                                            className="rounded-[var(--r-card)] px-4 py-3.5 text-[13.5px] text-muted-foreground"
                                                            style={{ background: 'var(--surface-sunken)' }}
                                                        >
                                                            {t('receipts.review.noTransaction')}
                                                        </div>
                                                    )}
                                                </div>

                                                {/* More transactions from this receipt: the form opens the split with this one as the first part.
                                                Like re-splitting, only while the transaction is not confirmed yet. */}
                                                {linkedTx && (
                                                    <HintTooltip
                                                        className="-mt-3 self-start"
                                                        content={linkedTx.status === 'CONFIRMED' ? t('receipts.split.addTransactionLocked') : null}
                                                    >
                                                        <button
                                                            type="button"
                                                            onClick={startSplit}
                                                            disabled={linkedTx.status === 'CONFIRMED'}
                                                            className="inline-flex items-center gap-1.5 text-[13px] font-bold text-purple-700 transition-colors hover:text-purple-900 disabled:cursor-not-allowed disabled:opacity-50"
                                                        >
                                                            <Plus size={15} />
                                                            {t('receipts.split.addTransaction')}
                                                        </button>
                                                    </HintTooltip>
                                                )}

                                                {/* Bank matching of the transaction; editable while it is not confirmed. */}
                                                {linkedTx && !linkedTx.privatelyPaid && <BankMatchSection tx={linkedTx} className="" />}
                                            </>
                                        )}
                                    </div>
                                )}

                                {detailTab === 'receipt' && (
                                    <div className="flex flex-col gap-6">
                                        <div>
                                            <Eyebrow icon={<FileText size={14} />} className="mb-[11px]">
                                                {t('receipts.review.fileInfo')}
                                            </Eyebrow>
                                            <InfoRows rows={fileRows} />
                                        </div>

                                        {/* Values the analysis read from the file; while editing they can be applied field by field. Only
                                        shown while the analysis runs or when it actually recognized values. */}
                                        {(isAnalyzing || hasScannedValues) && (
                                            <div>
                                                <Eyebrow icon={<Sparkles size={14} />} className="mb-[11px]">
                                                    {t('receipts.review.extractedValues')}
                                                </Eyebrow>
                                                {isAnalyzing && !receiptHasData ? (
                                                    <div className="flex items-center gap-2.5 py-4 text-[13px] text-muted-foreground">
                                                        <Loader2 size={16} className="animate-spin text-purple-700" />
                                                        {t('receipts.review.analyzing')}
                                                    </div>
                                                ) : hasScannedValues ? (
                                                    <InfoRows
                                                        rows={(
                                                            [
                                                                [t('receipts.review.name'), aiName, !!aiName && aiName !== name, () => setName(aiName!)],
                                                                [
                                                                    `${t('receipts.review.amount')} (${symbol})`,
                                                                    aiAmount ? format(aiTotal) : undefined,
                                                                    !!aiAmount && aiTotal !== parseAllocationAmount(amount),
                                                                    () => setAmount(aiAmount!),
                                                                ],
                                                                [
                                                                    t('receipts.review.date'),
                                                                    aiDate ? fmtDate(aiDate) : undefined,
                                                                    !!aiDate && aiDate !== date,
                                                                    () => setDate(aiDate!),
                                                                ],
                                                                [
                                                                    senderLabel,
                                                                    aiCounterparty,
                                                                    !!aiCounterparty && aiCounterparty !== senderName,
                                                                    () => setSenderName(aiCounterparty!),
                                                                ],
                                                            ] as [string, string | undefined, boolean, () => void][]
                                                        ).map(([label, value, differs, apply]): [string, React.ReactNode] => [
                                                            label,
                                                            <span key={label} className="inline-flex items-center gap-3">
                                                                <span>{value || '—'}</span>
                                                                {!locked && differs && (
                                                                    <button
                                                                        type="button"
                                                                        onClick={() => {
                                                                            apply();
                                                                        }}
                                                                        className="text-[12.5px] font-bold text-purple-700 hover:text-purple-900"
                                                                    >
                                                                        {t('receipts.review.applySuggestion')}
                                                                    </button>
                                                                )}
                                                            </span>,
                                                        ])}
                                                    />
                                                ) : null}
                                            </div>
                                        )}
                                    </div>
                                )}
                            </fieldset>
                        </div>

                        {/* Footer */}
                        {!readOnly && (
                            <div className="flex items-center gap-2.5 border-t border-border-soft px-6 py-4" style={{ background: 'var(--drawer-bg)' }}>
                                <BaseButton
                                    variant="ghost"
                                    size="icon"
                                    onClick={() => setConfirmDeleteOpen(true)}
                                    disabled={deleteMutation.isPending}
                                    aria-label={t('receipts.review.delete')}
                                    title={t('receipts.review.delete')}
                                    className="h-[42px] w-[42px] text-[var(--negative)] hover:bg-[var(--negative-surface)] hover:text-[var(--negative)]"
                                >
                                    <Trash2 />
                                </BaseButton>
                                {canReanalyze && (
                                    <BaseButton
                                        variant="ghost"
                                        size="icon"
                                        onClick={() =>
                                            doc.id && reanalyzeMutation.mutate(doc.id, { onSuccess: () => showInfo(t('receipts.toast.reanalyzeStarted')) })
                                        }
                                        disabled={reanalyzeMutation.isPending}
                                        aria-label={t('receipts.review.reanalyze')}
                                        title={t('receipts.review.reanalyze')}
                                        className="h-[42px] w-[42px] text-muted-foreground hover:bg-[var(--surface-sunken)] hover:text-foreground"
                                    >
                                        <RefreshCw className={reanalyzeMutation.isPending ? 'animate-spin' : ''} />
                                    </BaseButton>
                                )}
                                <div className="flex-1" />
                                {splitting ? (
                                    <>
                                        {locked && (
                                            <BaseButton
                                                variant="ghost"
                                                onClick={cancelSplit}
                                                disabled={busy}
                                                className={cn(footerBtn, 'text-muted-foreground')}
                                            >
                                                {t('common.cancel')}
                                            </BaseButton>
                                        )}
                                        {/* A draft keeps the receipt in review; on a confirmed receipt it takes the confirmation back,
                                        so the tooltip says so. */}
                                        <HintTooltip content={locked ? t('receipts.split.saveDraftReopenHint') : t('receipts.split.saveDraftHint')}>
                                            <BaseButton
                                                variant="tonal"
                                                onClick={() => saveSplit(false)}
                                                disabled={busy || amountInvalid || splitAmountInvalid}
                                                className={footerBtn}
                                            >
                                                {replaceParts.isPending ? '…' : t('receipts.review.save')}
                                            </BaseButton>
                                        </HintTooltip>
                                        <HintTooltip
                                            className={splitEditor.blocked ? 'cursor-not-allowed' : undefined}
                                            onMouseEnter={splitEditor.blocked ? splitEditor.markAttempted : undefined}
                                            content={
                                                splitEditor.blocked ? (
                                                    <>
                                                        <span className="font-bold">{t('receipts.split.incomplete')}</span>
                                                        {splitEditor.reasons.map((r) => (
                                                            <span key={r} className="mt-0.5 block tabular-nums">
                                                                {r}
                                                            </span>
                                                        ))}
                                                    </>
                                                ) : (
                                                    t('receipts.split.confirmHint')
                                                )
                                            }
                                        >
                                            <BaseButton
                                                variant="default"
                                                onClick={() => saveSplit(true)}
                                                disabled={busy || splitEditor.blocked || amountInvalid}
                                                className={footerBtn}
                                            >
                                                <Check size={16} strokeWidth={2.5} />
                                                {replaceParts.isPending ? '…' : splitConfirmLabel}
                                            </BaseButton>
                                        </HintTooltip>
                                    </>
                                ) : editingReceipt ? (
                                    <>
                                        <BaseButton
                                            variant="ghost"
                                            onClick={cancelEditReceipt}
                                            disabled={busy}
                                            className={cn(footerBtn, 'text-muted-foreground')}
                                        >
                                            {t('common.cancel')}
                                        </BaseButton>
                                        <HintTooltip
                                            content={
                                                formMissingGroups.length > 0 ? (
                                                    <>
                                                        <span className="font-bold">{t('transactions.confirmBlockers.title')}</span>
                                                        <span className="mt-0.5 block">{formMissingGroups.map((g) => g.name).join(', ')}</span>
                                                    </>
                                                ) : null
                                            }
                                        >
                                            <BaseButton
                                                variant="default"
                                                onClick={saveEditReceipt}
                                                disabled={busy || formMissingGroups.length > 0 || amountInvalid}
                                                className={footerBtn}
                                            >
                                                <Check size={16} strokeWidth={2.5} />
                                                {updateMutation.isPending || updateTransaction.isPending ? '…' : t('receipts.review.save')}
                                            </BaseButton>
                                        </HintTooltip>
                                    </>
                                ) : locked ? (
                                    <>
                                        {!isSplitDoc && linkedTx?.status === 'DRAFT' && (
                                            <BaseButton
                                                variant="tonal"
                                                onClick={startEditReceipt}
                                                className={cn(footerBtn, 'animate-in fade-in slide-in-from-right-2 duration-300')}
                                            >
                                                <Pencil size={15} />
                                                {t('receipts.review.editReceipt')}
                                            </BaseButton>
                                        )}
                                        {isSplitDoc && (
                                            <HintTooltip content={canEditSplit ? null : t('receipts.split.editSplitLocked')}>
                                                <BaseButton
                                                    variant="tonal"
                                                    onClick={startSplit}
                                                    disabled={!canEditSplit}
                                                    className={cn(footerBtn, 'animate-in fade-in slide-in-from-right-2 duration-300')}
                                                >
                                                    <Pencil size={15} />
                                                    {t('receipts.split.editSplit')}
                                                </BaseButton>
                                            </HintTooltip>
                                        )}
                                        {!isSplitDoc && linkedTx?.status === 'DRAFT' && (
                                            <HintTooltip content={txConfirmBlockers}>
                                                <BaseButton
                                                    variant="default"
                                                    onClick={handleConfirmTransaction}
                                                    disabled={confirmTransaction.isPending || !canConfirmTx}
                                                    className={cn(footerBtn, 'animate-in fade-in slide-in-from-right-2 duration-300')}
                                                >
                                                    <Check size={16} strokeWidth={2.5} />
                                                    {confirmTransaction.isPending ? '…' : t('receipts.review.confirmTransaction')}
                                                </BaseButton>
                                            </HintTooltip>
                                        )}
                                        {/* Everything is saved at this point; only once everything is booked; a draft transaction still has its own confirm button. */}
                                        {receiptBooked && (
                                            <BaseButton
                                                variant="default"
                                                onClick={() => {
                                                    if (nextDoc && onNext) {
                                                        onNext(nextDoc);
                                                    } else {
                                                        showSuccess(t('receipts.toast.allDone'));
                                                        onClose();
                                                    }
                                                }}
                                                className={cn(footerBtn, 'animate-in fade-in slide-in-from-right-2 duration-300')}
                                            >
                                                {nextDoc && onNext ? t('receipts.review.nextReceipt') : t('receipts.review.finish')}
                                            </BaseButton>
                                        )}
                                    </>
                                ) : (
                                    <>
                                        {/* Saving is a draft: the receipt stays in review until it is confirmed. */}
                                        <HintTooltip content={t('receipts.review.saveDraftHint')}>
                                            <BaseButton variant="tonal" onClick={handleSave} disabled={busy || amountInvalid} className={footerBtn}>
                                                {(updateMutation.isPending || updateTransaction.isPending) && !confirmMutation.isPending
                                                    ? '…'
                                                    : t('receipts.review.save')}
                                            </BaseButton>
                                        </HintTooltip>
                                        <HintTooltip
                                            content={
                                                formMissingGroups.length > 0 ? (
                                                    <>
                                                        <span className="font-bold">{t('transactions.confirmBlockers.title')}</span>
                                                        <span className="mt-0.5 block">{formMissingGroups.map((g) => g.name).join(', ')}</span>
                                                    </>
                                                ) : null
                                            }
                                        >
                                            <BaseButton
                                                variant="default"
                                                onClick={handleCreateTransaction}
                                                disabled={busy || formMissingGroups.length > 0 || amountInvalid}
                                                className={footerBtn}
                                            >
                                                <Check size={16} strokeWidth={2.5} />
                                                {confirmMutation.isPending
                                                    ? '…'
                                                    : isBankReconcile
                                                      ? t('receipts.review.confirmReceipt')
                                                      : t('receipts.review.createTransaction')}
                                            </BaseButton>
                                        </HintTooltip>
                                    </>
                                )}
                            </div>
                        )}
                    </>
                )}
            </div>

            <ConfirmDialog
                open={confirmDeleteOpen}
                onOpenChange={setConfirmDeleteOpen}
                title={t('receipts.deleteConfirm')}
                description={t('receipts.review.deleteConfirmText')}
                confirmLabel={t('receipts.review.delete')}
                cancelLabel={t('receipts.review.cancel')}
                onConfirm={handleDelete}
                destructive
                loading={deleteMutation.isPending}
            />

            <ConfirmDialog
                open={unbookedOpen}
                onOpenChange={setUnbookedOpen}
                title={t('receipts.split.unbooked.title')}
                description={t('receipts.split.unbooked.text', { amount: format(splitEditor.sum.unassigned) })}
                confirmLabel={t('receipts.split.unbooked.confirm')}
                cancelLabel={t('receipts.split.unbooked.cancel')}
                onConfirm={() => {
                    setUnbookedOpen(false);
                    saveSplit(true, true);
                }}
            />

            <ConfirmDialog
                open={confirmDiscardOpen}
                onOpenChange={setConfirmDiscardOpen}
                title={t('receipts.review.discardTitle')}
                description={t('receipts.review.discardText')}
                confirmLabel={t('receipts.review.discardConfirm')}
                cancelLabel={t('receipts.review.keepEditing')}
                onConfirm={() => {
                    setConfirmDiscardOpen(false);
                    onClose();
                }}
                destructive
            />
        </>
    );
}

// ─── Document Row ─────────────────────────────────────────────────────────────

function DocumentRow({
    doc,
    bommelName,
    onClick,
    selected,
    bulkSelected,
    onToggleBulk,
}: {
    doc: DocumentResponse;
    bommelName: string | undefined;
    onClick: () => void;
    selected: boolean;
    bulkSelected: boolean;
    onToggleBulk: () => void;
}) {
    const { format } = useCurrency();
    const { t } = useTranslation();
    const hideBommel = useMediaQuery(HIDE_BOMMEL_QUERY);
    const prefetchTransaction = usePrefetchTransaction();
    const status = getDocumentReviewStatus(doc);
    const amount = doc.total != null ? Number(doc.total) : null;
    const outgoing = doc.direction === 'OUTGOING';
    const transactionId = doc.transactionId;

    return (
        <DataTableRow
            columns={hideBommel ? DOC_GRID_NARROW : DOC_GRID}
            highlighted={selected || bulkSelected}
            onClick={onClick}
            onHoverIntent={transactionId != null ? () => prefetchTransaction(transactionId) : undefined}
        >
            <RowCheckbox checked={bulkSelected} onToggle={onToggleBulk} ariaLabel={t('receipts.bulk.selectRow')} />

            {/* Document name */}
            <span className="flex items-center gap-3 min-w-0">
                <span
                    className="w-9 h-9 flex items-center justify-center rounded-[10px] flex-shrink-0 text-base"
                    style={{ background: 'var(--accent-surface)' }}
                >
                    {fileIcon(doc.fileContentType)}
                </span>
                <span className="flex flex-col min-w-0">
                    <span className="font-bold text-[14px] text-foreground truncate leading-snug">{doc.name || doc.fileName || '—'}</span>
                    <span className="text-[12px] text-muted-foreground truncate leading-snug">
                        {doc.uploadChannel === 'UPLOAD_LINK' ? (
                            <span className="inline-flex items-center gap-1" title={t('receipts.uploadLink.hint')}>
                                <Link2 size={12} className="flex-shrink-0" />
                                {[t('receipts.uploadLink.by', { name: doc.uploadedBy }), doc.senderName].filter(Boolean).join(' · ')}
                            </span>
                        ) : doc.uploadChannel === 'WHATSAPP' ? (
                            <span className="inline-flex items-center gap-1" title={t('receipts.whatsapp.hint')}>
                                <MessageCircle size={12} className="flex-shrink-0" />
                                {[t('receipts.whatsapp.by', { name: doc.uploadedBy }), doc.senderName].filter(Boolean).join(' · ')}
                            </span>
                        ) : (
                            (doc.senderName ?? '')
                        )}
                    </span>
                </span>
            </span>

            {/* Bommel, stays empty when the receipt has none */}
            {!hideBommel && (
                <span className="min-w-0">
                    {bommelName && (
                        <span className="block truncate text-[13.5px] text-muted-foreground" title={bommelName}>
                            {bommelName}
                        </span>
                    )}
                </span>
            )}

            {/* Date */}
            <span className="text-[13.5px] text-muted-foreground whitespace-nowrap tabular-nums">{fmtDate(doc.transactionTime)}</span>

            {/* Created at */}
            <span className="text-[13px] text-[var(--ink-faint)] whitespace-nowrap tabular-nums">{fmtDate(doc.createdAt)}</span>

            {/* Status */}
            <span className="flex items-center">
                <StatusBadge status={status} />
            </span>

            {/* Amount, signed by document direction */}
            <span
                className="text-right font-bold tabular-nums whitespace-nowrap"
                style={{ fontSize: 14.5, color: amount == null ? 'var(--ink-faint)' : outgoing ? 'var(--positive)' : 'var(--negative)' }}
            >
                {amount != null ? `${outgoing ? '+' : '–'} ${format(Math.abs(amount))}` : '—'}
            </span>
        </DataTableRow>
    );
}

// ─── Upload Dropzone ──────────────────────────────────────────────────────────

// Largest receipt accepted for upload. Kept in sync with the backend limits (org service and the
// az-document-ai analysis service, both `quarkus.http.limits.max-body-size=10M`). Enforced client-side so
// oversized files get a clear message instead of a backend 413.
const MAX_UPLOAD_MB = 10;
const MAX_UPLOAD_BYTES = MAX_UPLOAD_MB * 1024 * 1024;

// In dark mode --accent-surface sits right next to the card colour, so the icon tiles take the stronger step there.
const ICON_TILE = 'bg-[var(--accent-surface)] dark:bg-[var(--accent-surface-strong)]';

// Why an upload failed. The first two are caught in the browser before anything is sent.
type UploadErrorKind = 'tooLarge' | 'invalidType' | 'unauthorized' | 'network' | 'server' | 'unknown';

type UploadItem = {
    key: string;
    name: string;
    size: number;
    status: 'uploading' | 'done' | 'duplicate' | 'error';
    errorKind?: UploadErrorKind;
    // For a duplicate (409), the id of the existing document so the row can link to it.
    duplicateOfId?: number;
};

// How long the upload card stays outlined, with the hint bubble below it, after the setup step pointed to it.
const HIGHLIGHT_MS = 5000;
// Fade-out of the hint bubble before it unmounts.
const HINT_FADE_MS = 300;

// How long finished rows stay visible after the last upload of a batch settled. Duplicates a bit longer, so there is
// time to follow the link to the existing receipt.
const FINISHED_ROW_MS = 3000;
const DUPLICATE_ROW_MS = 4000;

const ACCEPTED_TYPES = { 'application/pdf': ['.pdf'], 'image/png': ['.png'], 'image/jpeg': ['.jpg', '.jpeg'] };

function fmtFileSize(bytes: number, locale: string): string {
    if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
    return `${(bytes / 1024 / 1024).toLocaleString(locale, { maximumFractionDigits: 1 })} MB`;
}

function uploadErrorKind(error: unknown): UploadErrorKind {
    if (isNetworkError(error)) return 'network';
    const status = getErrorStatus(error);
    if (status === 401 || status === 403) return 'unauthorized';
    if (status === 413) return 'tooLarge';
    if (status === 415) return 'invalidType';
    if (status != null && status >= 500) return 'server';
    return 'unknown';
}

function rejectionErrorKind(rejection: FileRejection): UploadErrorKind {
    const code = rejection.errors[0]?.code;
    if (code === 'file-too-large') return 'tooLarge';
    if (code === 'file-invalid-type') return 'invalidType';
    return 'unknown';
}

/**
 * Upload area of the receipts page. Idle it shows the dropzone and the analyze toggle. While files upload only their
 * rows are shown; files dropped meanwhile join the running batch. Once the batch has settled, a compact dropzone sits
 * above the rows; uploaded rows disappear after {@link FINISHED_ROW_MS} and duplicates after {@link DUPLICATE_ROW_MS}, failed rows stay until the user
 * removes them, so they can see which file failed and why. The analysis itself runs afterwards and shows in the table.
 */
function UploadZone({
    onUploaded,
    highlightRequested,
    onHighlightHandled,
}: {
    onUploaded: () => void;
    highlightRequested: boolean;
    onHighlightHandled: () => void;
}) {
    const { t, i18n } = useTranslation();
    const navigate = useNavigate();
    const uploadMutation = useUploadDocument({ toastErrors: false });
    // Remembered per browser, so the choice survives reloads.
    const [analyze, setAnalyze] = usePersistedState<boolean>('hopps.belege.autoAnalyze', true);
    const [items, setItems] = useState<UploadItem[]>([]);
    // Whether the upload area is collapsed to a slim bar, so the document list gets more room. The
    // component stays mounted while collapsed, so in-progress uploads keep running. The choice is remembered.
    const [collapsed, setCollapsed] = useState(() => localStorage.getItem('receipts.uploadCollapsed') === 'true');

    function toggleCollapsed() {
        setCollapsed((c) => {
            const next = !c;
            localStorage.setItem('receipts.uploadCollapsed', String(next));
            return next;
        });
    }

    const expand = useCallback(() => {
        setCollapsed(false);
        localStorage.setItem('receipts.uploadCollapsed', 'false');
    }, []);

    const onDrop = useCallback(
        (acceptedFiles: File[]) => {
            if (acceptedFiles.length === 0) return;
            // Opens the panel so the rows are visible, also when the files were dropped onto the collapsed bar.
            expand();
            const batch = acceptedFiles.map((file, i) => ({ key: `${Date.now()}-${i}-${file.name}`, file }));
            // New files join whatever is still listed: running uploads and failed rows the user has not removed yet.
            setItems((prev) => [...prev, ...batch.map(({ key, file }) => ({ key, name: file.name, size: file.size, status: 'uploading' as const }))]);

            // Each file goes up in its own request. As each one settles, its row flips and the document list is
            // refreshed right away, so results show up one by one. One failing upload does not abort the others.
            // Direction is chosen later in the detail view, not at upload.
            batch.forEach(({ key, file }) => {
                uploadMutation
                    .mutateAsync({ file, analyze, direction: 'INCOMING' })
                    .then(() => {
                        setItems((prev) => prev.map((it) => (it.key === key ? { ...it, status: 'done' } : it)));
                        onUploaded();
                    })
                    .catch((error) => {
                        const duplicateOfId = getDuplicateDocumentId(error);
                        setItems((prev) =>
                            prev.map((it) =>
                                it.key !== key
                                    ? it
                                    : duplicateOfId != null
                                      ? { ...it, status: 'duplicate', duplicateOfId }
                                      : { ...it, status: 'error', errorKind: uploadErrorKind(error) }
                            )
                        );
                    });
            });
        },
        [uploadMutation, analyze, onUploaded, expand]
    );

    // Files the dropzone rejected (too large, or an unsupported type) never reach onDrop; they get a failed row too.
    const onDropRejected = useCallback(
        (rejections: FileRejection[]) => {
            expand();
            setItems((prev) => [
                ...prev,
                ...rejections.map((r, i) => ({
                    key: `${Date.now()}-rejected-${i}-${r.file.name}`,
                    name: r.file.name,
                    size: r.file.size,
                    status: 'error' as const,
                    errorKind: rejectionErrorKind(r),
                })),
            ]);
        },
        [expand]
    );

    const isUploading = items.some((it) => it.status === 'uploading');

    // Once nothing is uploading any more, finished rows go away after a short moment. A new upload starting in the
    // meantime cancels the timers, so a batch is only cleared once all of it has settled. Keyed on `hasFinished` rather
    // than `items`, so dropping the uploaded rows does not restart the duplicate timer.
    const hasFinished = items.some((it) => it.status === 'done' || it.status === 'duplicate');
    useEffect(() => {
        if (isUploading || !hasFinished) return;
        const drop = (status: UploadItem['status']) => setItems((prev) => prev.filter((it) => it.status !== status));
        const doneTimer = setTimeout(() => drop('done'), FINISHED_ROW_MS);
        const duplicateTimer = setTimeout(() => drop('duplicate'), DUPLICATE_ROW_MS);
        return () => {
            clearTimeout(doneTimer);
            clearTimeout(duplicateTimer);
        };
    }, [isUploading, hasFinished]);

    const { getRootProps, getInputProps, isDragActive } = useDropzone({
        onDrop,
        onDropRejected,
        accept: ACCEPTED_TYPES,
        maxSize: MAX_UPLOAD_BYTES,
        multiple: true,
    });

    // Setup step "Belege hochladen": expand the panel, outline it and show a hint bubble pointing at it for a few
    // seconds, so it is clear where files go. 'leaving' keeps the bubble mounted while it fades out.
    const [hint, setHint] = useState<'off' | 'on' | 'leaving'>('off');
    const highlighted = hint === 'on';
    useEffect(() => {
        if (!highlightRequested) return;
        expand();
        setHint('on');
        onHighlightHandled();
    }, [highlightRequested, expand, onHighlightHandled]);
    useEffect(() => {
        if (hint === 'off') return;
        const timer = setTimeout(() => setHint(hint === 'on' ? 'leaving' : 'off'), hint === 'on' ? HIGHLIGHT_MS : HINT_FADE_MS);
        return () => clearTimeout(timer);
    }, [hint]);

    // Drop target around the whole card while the dropzone itself is not shown: when collapsed, and while uploading
    // (files dropped then join the running batch). Click is disabled (noClick) so clicking the bar still toggles
    // collapse instead of opening a file dialog.
    const passiveDropzone = useDropzone({
        onDrop,
        onDropRejected,
        accept: ACCEPTED_TYPES,
        maxSize: MAX_UPLOAD_BYTES,
        multiple: true,
        noClick: true,
        noKeyboard: true,
    });
    const passive = collapsed || isUploading;
    const dragOverPassive = passive && passiveDropzone.isDragActive;

    const uploadCount = items.filter((it) => it.status !== 'error').length;
    const settledCount = items.filter((it) => it.status === 'done' || it.status === 'duplicate').length;
    const errorCount = items.filter((it) => it.status === 'error').length;

    const removeItem = (key: string) => setItems((prev) => prev.filter((it) => it.key !== key));
    const removeErrors = () => setItems((prev) => prev.filter((it) => it.status !== 'error'));

    const header = (
        <button
            type="button"
            onClick={toggleCollapsed}
            aria-expanded={!collapsed}
            aria-label={collapsed ? t('receipts.upload.expand') : t('receipts.upload.collapse')}
            className="w-full flex items-center gap-3"
        >
            <span className={cn('w-9 h-9 rounded-[10px] flex items-center justify-center flex-shrink-0', ICON_TILE)}>
                {isUploading ? <Loader2 size={18} className="text-purple-700 animate-spin" /> : <Upload size={18} className="text-purple-700" />}
            </span>
            <span className="flex flex-col min-w-0 flex-1 text-left">
                <span className="text-[14px] font-bold text-foreground" style={{ fontFamily: FONT }}>
                    {t('receipts.upload.sectionTitle')}
                </span>
                {(collapsed || dragOverPassive) && (
                    <span className="text-[12px] text-[var(--ink-faint)] truncate" style={{ fontFamily: FONT }}>
                        {dragOverPassive
                            ? t('receipts.upload.dropzoneActive')
                            : isUploading
                              ? t('receipts.upload.progress', { done: settledCount, total: uploadCount })
                              : t('receipts.upload.hint')}
                    </span>
                )}
            </span>
            <ChevronDown size={18} className={cn('text-[var(--ink-faint)] transition-transform flex-shrink-0', collapsed ? '' : 'rotate-180')} />
        </button>
    );

    // Three states, as in the design handoff: idle (large dropzone + analyze toggle), uploading (file rows only) and
    // settled with rows left (compact dropzone on top, rows below, toggle still hidden).
    const card = (
        <>
            {header}

            {!collapsed && (
                <div className="mt-4 flex flex-col gap-3">
                    {items.length > 0 && !isUploading && (
                        <div
                            {...getRootProps()}
                            className={cn(
                                'flex items-center gap-3 rounded-[14px] border-2 border-dashed py-2.5 pl-3.5 pr-3 cursor-pointer transition-all',
                                isDragActive
                                    ? 'border-primary bg-[var(--accent-surface)]'
                                    : 'border-border-soft hover:border-[var(--purple-300)] hover:bg-[var(--surface-sunken)]'
                            )}
                        >
                            <input {...getInputProps()} />
                            <span className={cn('w-[34px] h-[34px] rounded-[10px] flex items-center justify-center flex-shrink-0', ICON_TILE)}>
                                <Upload size={17} className="text-purple-700" />
                            </span>
                            <span className="flex-1 min-w-0 truncate text-[14px] font-bold text-foreground" style={{ fontFamily: FONT }}>
                                {isDragActive ? t('receipts.upload.dropzoneActive') : t('receipts.upload.dropzoneMore')}
                            </span>
                            <BaseButton type="button" variant="tonal" size="sm" className="font-bold">
                                {t('receipts.upload.chooseFiles')}
                            </BaseButton>
                        </div>
                    )}

                    {items.length === 0 && (
                        <div
                            {...getRootProps()}
                            className={cn(
                                'flex flex-col items-center justify-center gap-3 rounded-[14px] border-2 border-dashed py-10 px-6 cursor-pointer transition-all',
                                isDragActive
                                    ? 'border-primary bg-[var(--accent-surface)]'
                                    : 'border-border-soft hover:border-[var(--purple-300)] hover:bg-[var(--surface-sunken)]'
                            )}
                        >
                            <input {...getInputProps()} />
                            <div
                                className={cn(
                                    'w-14 h-14 rounded-full flex items-center justify-center',
                                    isDragActive ? 'bg-[var(--accent-surface-strong)]' : ICON_TILE
                                )}
                            >
                                <Upload size={26} className="text-purple-700" />
                            </div>
                            <div className="text-center">
                                <p className="font-bold text-[15px] text-foreground" style={{ fontFamily: FONT }}>
                                    {isDragActive ? t('receipts.upload.dropzoneActive') : t('receipts.upload.dropzone')}
                                </p>
                                <p className="mt-1 text-[13px] text-[var(--ink-faint)]" style={{ fontFamily: FONT }}>
                                    {t('receipts.upload.hint')}
                                </p>
                            </div>
                        </div>
                    )}

                    {/* One row per file: running uploads, for a short moment the finished ones, failed ones until removed. */}
                    {items.length > 0 && (
                        <div className="flex flex-col gap-1.5">
                            {!isUploading && errorCount > 1 && (
                                <div className="flex items-center justify-between px-1">
                                    <p className="text-[12px] font-semibold text-muted-foreground">{t('receipts.upload.failedCount', { count: errorCount })}</p>
                                    <button type="button" onClick={removeErrors} className="text-[12px] font-bold text-purple-700 hover:text-purple-900">
                                        {t('receipts.upload.removeAll')}
                                    </button>
                                </div>
                            )}
                            {items.map((it) => {
                                const failed = it.status === 'error';
                                return (
                                    <div
                                        key={it.key}
                                        role={failed ? 'alert' : undefined}
                                        className="flex items-center gap-3 rounded-[12px] border px-3.5 py-[9px]"
                                        style={{
                                            borderColor: failed ? 'color-mix(in oklch, var(--negative) 28%, transparent)' : 'var(--border-soft)',
                                            background: failed ? 'var(--negative-surface)' : 'var(--surface-sunken)',
                                        }}
                                    >
                                        <span
                                            className="w-[26px] h-[26px] rounded-full flex items-center justify-center flex-shrink-0"
                                            style={{
                                                background: failed
                                                    ? undefined
                                                    : it.status === 'done'
                                                      ? 'var(--positive-surface)'
                                                      : it.status === 'duplicate'
                                                        ? 'var(--warning-surface)'
                                                        : 'var(--accent-surface)',
                                            }}
                                        >
                                            {it.status === 'uploading' && <Loader2 size={14} className="text-purple-700 animate-spin" />}
                                            {it.status === 'done' && <Check size={14} strokeWidth={2.5} className="text-[var(--positive)]" />}
                                            {it.status === 'duplicate' && <AlertCircle size={14} className="text-[var(--warning)]" />}
                                            {failed && <AlertCircle size={14} className="text-[var(--negative)]" />}
                                        </span>
                                        <span className="flex-1 min-w-0 truncate text-[14px] font-semibold text-foreground">{it.name}</span>
                                        <span className="flex-shrink-0 flex items-center gap-3 text-[13px] font-bold">
                                            {it.status === 'uploading' && <span className="text-muted-foreground">{t('receipts.upload.itemUploading')}</span>}
                                            {it.status === 'done' && <span className="text-[var(--positive)]">{t('receipts.upload.itemDone')}</span>}
                                            {it.status === 'duplicate' && (
                                                <>
                                                    <span className="text-[var(--warning)]">{t('receipts.upload.itemErrorDuplicate')}</span>
                                                    <button
                                                        type="button"
                                                        onClick={() => navigate(`/receipts?id=${it.duplicateOfId}`)}
                                                        className="inline-flex items-center gap-1 text-purple-700 hover:underline"
                                                    >
                                                        <ExternalLink size={12} />
                                                        {t('receipts.upload.viewExisting')}
                                                    </button>
                                                </>
                                            )}
                                            {failed && (
                                                <span className="text-[12.5px] font-semibold text-[var(--negative)]">
                                                    {t(`receipts.upload.errors.${it.errorKind ?? 'unknown'}`, { max: MAX_UPLOAD_MB })}
                                                    {/* The size only helps when it is the reason. */}
                                                    {it.errorKind === 'tooLarge' && (
                                                        <>
                                                            {' · '}
                                                            <span className="tabular-nums">{fmtFileSize(it.size, i18n.language)}</span>
                                                        </>
                                                    )}
                                                </span>
                                            )}
                                            {failed && (
                                                <BaseButton
                                                    type="button"
                                                    variant="ghost"
                                                    size="icon"
                                                    onClick={() => removeItem(it.key)}
                                                    aria-label={t('receipts.upload.remove')}
                                                    title={t('receipts.upload.remove')}
                                                    className="h-7 w-7 text-[var(--negative)] hover:bg-[var(--background-secondary)] hover:text-[var(--negative)]"
                                                >
                                                    <X />
                                                </BaseButton>
                                            )}
                                        </span>
                                    </div>
                                );
                            })}
                        </div>
                    )}

                    {/* AI analyze toggle: only in the idle state. What the analysis does is explained in the info tooltip. */}
                    {items.length === 0 && (
                        <div
                            className="flex items-center gap-3 rounded-2xl border px-4 py-3 transition-colors"
                            style={{
                                borderColor: analyze ? 'color-mix(in oklch, var(--primary) 32%, transparent)' : 'var(--border-soft)',
                                background: analyze ? 'var(--accent-surface)' : 'var(--surface-sunken)',
                                fontFamily: FONT,
                            }}
                        >
                            <BaseSwitch id="receipts-auto-analyze" checked={analyze} onCheckedChange={setAnalyze} />
                            <label
                                htmlFor="receipts-auto-analyze"
                                className={cn('cursor-pointer text-[14px] font-extrabold', analyze ? 'text-purple-700' : 'text-foreground')}
                            >
                                {t('receipts.upload.analyzeLabel')}
                            </label>
                            <InfoTooltip
                                content={t('receipts.upload.analyzeHint')}
                                label={t('receipts.upload.analyzeHint')}
                                className="text-muted-foreground hover:text-foreground"
                            />
                        </div>
                    )}
                </div>
            )}
        </>
    );

    return (
        <div
            className={cn(
                'relative rounded-[18px] border px-5 py-4 transition-[border-color,box-shadow] duration-700',
                highlighted ? 'border-primary' : 'border-border-soft'
            )}
            style={{
                background: 'var(--background-secondary)',
                boxShadow: highlighted ? '0 0 0 4px color-mix(in oklch, var(--primary) 25%, transparent), var(--shadow-md)' : 'var(--shadow-md)',
            }}
        >
            {passive ? (
                <div
                    {...passiveDropzone.getRootProps()}
                    className={cn(
                        '-mx-2 -my-1 px-2 py-1 rounded-[12px] transition-colors',
                        dragOverPassive && 'bg-[var(--accent-surface)] ring-2 ring-inset ring-primary'
                    )}
                >
                    <input {...passiveDropzone.getInputProps()} />
                    {card}
                </div>
            ) : (
                card
            )}

            {hint !== 'off' && (
                <button
                    type="button"
                    role="status"
                    onClick={() => setHint('leaving')}
                    className={cn(
                        'absolute left-1/2 top-full z-20 mt-3 -translate-x-1/2 rounded-xl px-4 py-2.5 text-left text-[13.5px] font-bold text-white shadow-lg',
                        hint === 'on' ? 'animate-in fade-in slide-in-from-top-2 duration-300' : 'animate-out fade-out fill-mode-forwards duration-300'
                    )}
                    style={{ background: 'var(--banner-ink)', fontFamily: FONT, width: 'max-content', maxWidth: 'min(360px, calc(100vw - 32px))' }}
                >
                    {/* Arrow pointing up at the upload card */}
                    <span
                        aria-hidden="true"
                        className="absolute left-1/2 -top-1.5 h-3 w-3 -translate-x-1/2 rotate-45"
                        style={{ background: 'var(--banner-ink)' }}
                    />
                    {t('receipts.upload.setupHint')}
                </button>
            )}
        </div>
    );
}

// ─── Main View ────────────────────────────────────────────────────────────────

export function BelegeView() {
    const { t } = useTranslation();
    usePageTitle(t('receipts.title'));

    // Selected status segments; empty means every receipt. New storage key: the old one held a single tab id.
    const [statusFilter, setStatusFilter] = usePersistedState<ReceiptStatus[]>('hopps.belege.statusFilter', ['unreviewed']);
    const [sortBy, setSortBy] = usePersistedState<'createdAt' | 'updatedAt' | 'transactionTime' | 'total'>('hopps.belege.sortBy', 'createdAt');
    const [sortDir, setSortDir] = usePersistedState<'asc' | 'desc'>('hopps.belege.sortDir', 'desc');
    const [selectedDoc, setSelectedDoc] = useState<DocumentResponse | null>(null);
    const [selectedIds, setSelectedIds] = useState<Set<number>>(new Set());
    const [bulkDeleteOpen, setBulkDeleteOpen] = useState(false);
    const [search, setSearch] = useState('');
    const bulkDelete = useDeleteDocument({ silent: true });
    // Board members and auditors cannot upload, re-analyze or delete receipts (issue #959).
    const canEdit = useCanEditBookkeeping();

    const { data: allDocs, isLoading, refetch } = useDocuments();

    // Bommel filter, set from the URL (?bommelId=) e.g. by the Bommel detail panel: the chosen Bommel first, then its
    // sub-Bommel when the panel included them. Empty means every Bommel.
    const [bommelFilter, setBommelFilter] = useState<number[]>([]);
    const docs = ((allDocs ?? []) as DocumentResponse[]).filter((d) => bommelFilter.length === 0 || (d.bommelId != null && bommelFilter.includes(d.bommelId)));

    const queryClient = useQueryClient();
    const { showWarning, showInfo, showSuccess, showError } = useToast();
    const reanalyzeDocuments = useReanalyzeDocuments();

    // Receipts that can be (re-)analyzed: previously failed or never analyzed. Drives both the button's
    // visibility and which documents the bulk action targets — already-analyzed receipts are left untouched.
    const reanalyzable = docs.filter(canReanalyzeDocument);

    // Selected receipts that can be analyzed again: not confirmed, with a file, and not already being analyzed. Unlike
    // the "re-analyze all" action this includes receipts whose analysis succeeded, the same as the button in the drawer.
    const reanalyzableSelected = docs.filter(
        (d) =>
            d.id != null &&
            selectedIds.has(d.id) &&
            d.documentStatus !== 'CONFIRMED' &&
            !!d.fileName &&
            d.analysisStatus !== 'PENDING' &&
            d.analysisStatus !== 'ANALYZING'
    );

    async function handleReanalyzeSelected() {
        const ids = reanalyzableSelected.map((d) => d.id).filter((id): id is number => id != null);
        if (ids.length === 0) return;
        const count = await reanalyzeDocuments.mutateAsync(ids);
        showInfo(t('receipts.reanalyzeStarted', { count }));
    }

    async function handleReanalyzeAll() {
        const ids = reanalyzable.map((d) => d.id).filter((id): id is number => id != null);
        if (ids.length === 0) return;
        const count = await reanalyzeDocuments.mutateAsync(ids);
        showInfo(t('receipts.reanalyzeStarted', { count }));
    }

    // Load the organization's bommels so the detail view's bommel select is populated.
    const { organization } = useStore();
    const allBommels = useBommelsStore((s) => s.allBommels);
    const bommelCount = allBommels.length;
    const bommelNames = new Map(allBommels.map((b) => [b.id, b.name]));
    const hideBommel = useMediaQuery(HIDE_BOMMEL_QUERY);
    const loadBommels = useBommelsStore((s) => s.loadBommels);
    useEffect(() => {
        if (organization?.id && bommelCount === 0) {
            loadBommels(organization.id);
        }
    }, [organization?.id, bommelCount, loadBommels]);

    // Live updates: reload the whole document list whenever the backend signals a change (e.g. analysis finished).
    // The message carries the exact document ID, but we always reload the full list.
    useDocumentEvents(() => {
        queryClient.invalidateQueries({ queryKey: documentKeys.all });
    });

    // Notify the user when a receipt could not be analysed because the analysis service was unreachable.
    const toastedRef = useRef<Set<number>>(new Set());
    const seededRef = useRef(false);
    useEffect(() => {
        if (!allDocs) return;
        const unavailable = docs.filter((d) => d.analysisError === ANALYSIS_SERVICE_UNAVAILABLE && d.id != null);
        if (!seededRef.current) {
            // Don't notify for failures that already existed when the page opened — only for new ones.
            unavailable.forEach((d) => toastedRef.current.add(d.id!));
            seededRef.current = true;
            return;
        }
        for (const d of unavailable) {
            if (!toastedRef.current.has(d.id!)) {
                toastedRef.current.add(d.id!);
                showWarning(t('receipts.analysisUnavailable.title'), {
                    description: t('receipts.analysisUnavailable.description'),
                });
            }
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [allDocs]);

    // Open a specific document when navigated to with ?id= (e.g. from a linked transaction, or the duplicate-upload
    // link). The document may not be in the currently loaded/filtered list, so fall back to fetching it directly — that
    // way the deep link always opens its drawer.
    const [searchParams, setSearchParams] = useSearchParams();
    const idParam = searchParams.get('id');
    const { data: deepLinkedDoc } = useDocument(idParam ? Number(idParam) : undefined);
    // Open the deep-linked receipt once per id. The list refetches after every save, and re-opening on each refetch
    // would override what the user did meanwhile.
    const openedParamRef = useRef<string | null>(null);
    // The open receipt is mirrored to ?id=, so a reload opens it again. Replacing the history entry keeps the back
    // button leaving the page instead of stepping through every opened receipt.
    const openDocument = useCallback(
        (doc: DocumentResponse) => {
            setSelectedDoc(doc);
            if (doc.id == null) return;
            const id = String(doc.id);
            openedParamRef.current = id;
            setSearchParams(
                (prev) => {
                    prev.set('id', id);
                    return prev;
                },
                { replace: true }
            );
        },
        [setSearchParams]
    );
    useEffect(() => {
        if (!idParam) {
            openedParamRef.current = null;
            return;
        }
        if (openedParamRef.current === idParam) return;
        const found = (allDocs as DocumentResponse[] | undefined)?.find((d) => d.id === Number(idParam)) ?? deepLinkedDoc;
        if (found) {
            openedParamRef.current = idParam;
            openDocument(found);
        }
    }, [idParam, allDocs, deepLinkedDoc, openDocument]);

    // ?bommelId= (one id or a comma-separated list) and ?status= (unreviewed / confirmed, comma-separated) pre-filter the
    // list. Consumed once and cleared from the URL so they don't override later filter changes.
    useEffect(() => {
        const bommelParam = searchParams.get('bommelId');
        const statusParam = searchParams.get('status');
        if (!bommelParam && !statusParam) return;
        const ids = (bommelParam ?? '')
            .split(',')
            .map(Number)
            .filter((id) => Number.isInteger(id) && id > 0);
        if (ids.length > 0) setBommelFilter(ids);
        const statuses = (statusParam ?? '').split(',').filter((s): s is ReceiptStatus => RECEIPT_STATUS_SEGMENTS.some((seg) => seg.id === s));
        if (statuses.length > 0) setStatusFilter(statuses);
        searchParams.delete('bommelId');
        searchParams.delete('status');
        setSearchParams(searchParams, { replace: true });
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [searchParams]);

    // ?upload=1 (setup step "Belege hochladen") scrolls to the upload area and outlines it once.
    const uploadZoneRef = useRef<HTMLDivElement>(null);
    const uploadRequested = searchParams.get('upload') === '1';
    useEffect(() => {
        if (uploadRequested) uploadZoneRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }, [uploadRequested]);
    const clearUploadParam = useCallback(() => {
        setSearchParams(
            (prev) => {
                prev.delete('upload');
                return prev;
            },
            { replace: true }
        );
    }, [setSearchParams]);

    const closeDrawer = () => {
        setSelectedDoc(null);
        setSearchParams(
            (prev) => {
                prev.delete('id');
                return prev;
            },
            { replace: true }
        );
    };

    // Free-text search across the fields shown in the list (name, file name, sender) plus the amount. A purely numeric
    // term is additionally matched against the absolute total so a receipt can be found by pasting its amount.
    const searchTerm = search.trim().toLowerCase();
    const searchAmount = (() => {
        const normalized = search.trim().replace(/\s/g, '').replace(',', '.');
        if (!/^\d+(\.\d+)?$/.test(normalized)) return null;
        const n = Number(normalized);
        return Number.isFinite(n) ? Math.abs(n) : null;
    })();

    const matchesSearch = (doc: DocumentResponse) => {
        if (!searchTerm) return true;
        const matchesText =
            (doc.name ?? '').toLowerCase().includes(searchTerm) ||
            (doc.fileName ?? '').toLowerCase().includes(searchTerm) ||
            (doc.senderName ?? '').toLowerCase().includes(searchTerm);
        const matchesAmount = searchAmount != null && doc.total != null && Math.abs(Number(doc.total)) === searchAmount;
        return matchesText || matchesAmount;
    };
    const searched = docs.filter(matchesSearch);
    const filtered = statusFilter.length > 0 ? searched.filter((doc) => statusFilter.includes(receiptStatus(doc))) : searched;
    // Receipts the search matches but the selected status segments hide.
    const hiddenByStatus = searched.length - filtered.length;

    const sortValue = (d: DocumentResponse): number => {
        switch (sortBy) {
            case 'total':
                return d.total != null ? Number(d.total) : 0;
            case 'transactionTime':
                return d.transactionTime ? new Date(d.transactionTime).getTime() : 0;
            case 'updatedAt':
                return d.updatedAt ? new Date(d.updatedAt).getTime() : 0;
            default:
                return d.createdAt ? new Date(d.createdAt).getTime() : 0;
        }
    };
    const compareDocs = (a: DocumentResponse, b: DocumentResponse) => (sortDir === 'asc' ? sortValue(a) - sortValue(b) : sortValue(b) - sortValue(a));
    const sorted = [...filtered].sort(compareDocs);

    // The receipt "next" leads to: the following unreviewed one in the list order, regardless of the status filter,
    // otherwise the first unreviewed one. None left means the review is finished.
    const nextDoc = (() => {
        if (!selectedDoc) return null;
        const queue = docs.filter((d) => d.id === selectedDoc.id || d.documentStatus !== 'CONFIRMED').sort(compareDocs);
        const at = queue.findIndex((d) => d.id === selectedDoc.id);
        return queue.slice(at + 1).find((d) => d.id !== selectedDoc.id) ?? queue.find((d) => d.id !== selectedDoc.id) ?? null;
    })();

    // ── Bulk selection (for multi-delete) ──
    const pageIds = sorted.map((d) => d.id).filter((id): id is number => id != null);
    const allPageSelected = pageIds.length > 0 && pageIds.every((id) => selectedIds.has(id));
    const somePageSelected = pageIds.some((id) => selectedIds.has(id));

    const toggleSelect = (id: number) => {
        setSelectedIds((prev) => {
            const next = new Set(prev);
            if (next.has(id)) next.delete(id);
            else next.add(id);
            return next;
        });
    };

    // The header checkbox toggles the whole current (filtered) list.
    const toggleSelectAll = () => {
        setSelectedIds((prev) => {
            const next = new Set(prev);
            if (allPageSelected) pageIds.forEach((id) => next.delete(id));
            else pageIds.forEach((id) => next.add(id));
            return next;
        });
    };

    const clearSelection = () => setSelectedIds(new Set());

    const handleBulkDelete = async () => {
        const ids = Array.from(selectedIds);
        // allSettled so one failed delete doesn't abort the rest; the list refetches via query invalidation.
        const results = await Promise.allSettled(ids.map((id) => bulkDelete.mutateAsync(id)));
        const failed = results.filter((r) => r.status === 'rejected').length;
        const done = results.length - failed;
        // One summary instead of a toast per receipt.
        if (failed === 0) showSuccess(t('receipts.toast.bulkDeleted', { count: done }));
        else if (done === 0) showError(t('receipts.toast.bulkDeleteFailed'));
        else showWarning(t('receipts.toast.bulkDeletePartial', { done, failed }));
        if (selectedDoc?.id != null && selectedIds.has(selectedDoc.id)) closeDrawer();
        clearSelection();
        setBulkDeleteOpen(false);
    };

    // Toggle sorting from a table column header: same column flips direction, new column starts descending.
    const handleSort = (field: typeof sortBy) => {
        if (sortBy === field) {
            setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
        } else {
            setSortBy(field);
            setSortDir('desc');
        }
    };

    const unreviewedCount = docs.filter((d) => receiptStatus(d) === 'unreviewed').length;
    const statusCounts: Record<ReceiptStatus, number> = { unreviewed: unreviewedCount, confirmed: docs.length - unreviewedCount };
    const toggleStatus = (id: ReceiptStatus) => setStatusFilter((prev) => (prev.includes(id) ? prev.filter((s) => s !== id) : [...prev, id]));

    // Empty table, same cases as the transactions table: nothing uploaded yet, matches hidden by the status
    // segments (offers to show all statuses), or the search finds nothing.
    const emptyState =
        docs.length === 0 ? (
            <TableEmptyState icon={FileText} title={t('receipts.empty.firstTitle')} text={t('receipts.empty.firstText')} />
        ) : hiddenByStatus > 0 ? (
            <TableEmptyState
                icon={FileText}
                title={t('receipts.empty.noMatchTitle')}
                text={t('receipts.noResultsOtherStatus', { count: hiddenByStatus })}
                action={
                    <BaseButton
                        variant="ghost"
                        size="sm"
                        onClick={() => setStatusFilter([])}
                        className="rounded-[var(--btn-radius)] text-[13.5px] font-bold text-primary"
                    >
                        {t('transactions.showAllStatuses')}
                    </BaseButton>
                }
            />
        ) : (
            <TableEmptyState icon={FileText} title={t('receipts.empty.noMatchTitle')} text={t('receipts.empty.noMatchText')} />
        );

    return (
        <div className="flex flex-col w-full" style={{ fontFamily: FONT }}>
            {/* Header */}
            <div className="flex items-start justify-between gap-4 mb-5">
                <div>
                    <h1 className="font-bold text-foreground leading-tight" style={{ fontSize: 26 }}>
                        {t('receipts.title')}
                    </h1>
                </div>
            </div>

            {/* Upload zone */}
            {canEdit && (
                <div ref={uploadZoneRef} className="mb-4">
                    <UploadZone onUploaded={() => refetch()} highlightRequested={uploadRequested} onHighlightHandled={clearUploadParam} />
                </div>
            )}

            {/* Filter tabs + bulk re-analyze action */}
            <div className="flex items-center gap-2 mb-3 flex-wrap">
                <StatusSegments
                    ariaLabel={t('transactions.columns.status')}
                    segments={RECEIPT_STATUS_SEGMENTS.map((seg) => ({ ...seg, label: t(seg.labelKey), count: statusCounts[seg.id] }))}
                    selected={statusFilter}
                    onToggle={toggleStatus}
                />

                {bommelFilter.length > 0 && (
                    <FilterBadge
                        label={t(bommelFilter.length > 1 ? 'receipts.filter.bommelWithSub' : 'receipts.filter.bommel', {
                            name: bommelNames.get(bommelFilter[0]) ?? String(bommelFilter[0]),
                        })}
                        onRemove={() => setBommelFilter([])}
                    />
                )}

                {/* Right side: re-analyze action + search, pushed to the far right, aligned with the tabs. */}
                <div className="ml-auto flex items-center gap-2">
                    {/* Only shown when there are receipts that can actually be re-analyzed (failed / not yet analyzed). */}
                    {canEdit && reanalyzable.length > 0 && (
                        <button
                            type="button"
                            onClick={handleReanalyzeAll}
                            disabled={reanalyzeDocuments.isPending}
                            className="inline-flex h-11 items-center gap-[7px] whitespace-nowrap rounded-[var(--btn-radius)] border border-border-soft bg-[var(--background-secondary)] px-3.5 text-[13.5px] font-semibold text-muted-foreground transition-colors hover:border-purple-300 hover:text-foreground disabled:opacity-50"
                        >
                            <RefreshCw size={15} className={reanalyzeDocuments.isPending ? 'animate-spin' : ''} />
                            {t('receipts.reanalyzeAll')}
                            <span
                                className="grid place-items-center rounded-full px-[5px] text-[11.5px] font-extrabold text-purple-700"
                                style={{ minWidth: 20, height: 20, background: 'var(--accent-surface)' }}
                            >
                                {reanalyzable.length}
                            </span>
                        </button>
                    )}

                    {/* Search, same look as on the transactions page; wide enough to show the whole placeholder (plus icon and clear button padding) */}
                    <div
                        className="relative max-w-full text-[14.5px]"
                        style={{ width: `max(16rem, calc(${t('receipts.searchPlaceholder').length}ch + 74px))` }}
                    >
                        <Search size={17} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--ink-faint)] pointer-events-none" />
                        <input
                            type="text"
                            value={search}
                            onChange={(e) => setSearch(e.target.value)}
                            placeholder={t('receipts.searchPlaceholder')}
                            className="h-11 w-full rounded-xl border border-border-soft bg-[var(--background-secondary)] pl-[38px] pr-9 text-[14.5px] text-foreground transition-shadow placeholder:text-muted-foreground focus:border-primary focus:outline-none focus:ring-[3px] focus:ring-[var(--accent-surface)]"
                        />
                        {search && (
                            <button
                                type="button"
                                onClick={() => setSearch('')}
                                aria-label={t('receipts.searchClear')}
                                className="absolute right-3 top-1/2 -translate-y-1/2 text-[var(--ink-faint)] transition-colors hover:text-foreground"
                            >
                                <X size={15} />
                            </button>
                        )}
                    </div>
                </div>
            </div>

            {/* Bulk selection toolbar */}
            {canEdit && selectedIds.size > 0 && (
                <BulkActionBar
                    className="mb-3"
                    label={t('receipts.bulk.selectedCount', { n: selectedIds.size })}
                    clearLabel={t('receipts.bulk.clear')}
                    onClear={clearSelection}
                >
                    <BaseButton
                        variant="outline"
                        size="sm"
                        onClick={handleReanalyzeSelected}
                        disabled={reanalyzableSelected.length === 0 || reanalyzeDocuments.isPending}
                        className="gap-1.5 font-bold bg-[var(--background-secondary)]"
                    >
                        <RefreshCw className={reanalyzeDocuments.isPending ? 'animate-spin' : ''} />
                        {t('receipts.bulk.reanalyze', { n: reanalyzableSelected.length })}
                    </BaseButton>
                    <BaseButton
                        variant="destructive"
                        size="sm"
                        onClick={() => setBulkDeleteOpen(true)}
                        disabled={bulkDelete.isPending}
                        className="gap-1.5 font-bold"
                    >
                        <Trash2 />
                        {t('receipts.bulk.delete')}
                    </BaseButton>
                </BulkActionBar>
            )}

            {/* Document list */}
            <div>
                {isLoading ? (
                    <ReceiptsTableSkeleton hideBommel={hideBommel} />
                ) : (
                    <DataTable>
                        <DataTableHeader columns={hideBommel ? DOC_GRID_NARROW : DOC_GRID}>
                            {/* Select-all checkbox (current list) */}
                            <RowCheckbox
                                checked={allPageSelected ? true : somePageSelected ? 'mixed' : false}
                                onToggle={toggleSelectAll}
                                ariaLabel={t('receipts.bulk.selectAll')}
                            />
                            <HeaderCell>{t('receipts.columns.document')}</HeaderCell>
                            {!hideBommel && <HeaderCell>{t('transactions.columns.bommel')}</HeaderCell>}
                            <SortHeader
                                label={t('receipts.columns.date')}
                                active={sortBy === 'transactionTime'}
                                direction={sortDir}
                                onClick={() => handleSort('transactionTime')}
                                variant="klar"
                            />
                            <SortHeader
                                label={t('receipts.columns.createdAt')}
                                active={sortBy === 'createdAt'}
                                direction={sortDir}
                                onClick={() => handleSort('createdAt')}
                                variant="klar"
                            />
                            <HeaderCell>{t('receipts.columns.status')}</HeaderCell>
                            <SortHeader
                                label={t('receipts.columns.amount')}
                                active={sortBy === 'total'}
                                direction={sortDir}
                                onClick={() => handleSort('total')}
                                align="right"
                                variant="klar"
                            />
                        </DataTableHeader>

                        {sorted.length === 0 && emptyState}
                        {sorted.map((doc) => (
                            <DocumentRow
                                key={doc.id}
                                doc={doc}
                                bommelName={doc.bommelId != null ? bommelNames.get(doc.bommelId) : undefined}
                                onClick={() => openDocument(doc)}
                                selected={selectedDoc?.id === doc.id}
                                bulkSelected={doc.id != null && selectedIds.has(doc.id)}
                                onToggleBulk={() => doc.id != null && toggleSelect(doc.id)}
                            />
                        ))}
                    </DataTable>
                )}
            </div>

            {/* Review drawer */}
            <ReviewDrawer doc={selectedDoc} nextDoc={nextDoc} onNext={openDocument} onClose={closeDrawer} onDeleted={closeDrawer} />

            <ConfirmDialog
                open={bulkDeleteOpen}
                onOpenChange={setBulkDeleteOpen}
                title={t('receipts.bulk.confirmTitle')}
                description={t('receipts.bulk.confirmDesc', { n: selectedIds.size })}
                confirmLabel={t('receipts.bulk.delete')}
                cancelLabel={t('common.cancel')}
                onConfirm={handleBulkDelete}
                destructive
                loading={bulkDelete.isPending}
            />
        </div>
    );
}
