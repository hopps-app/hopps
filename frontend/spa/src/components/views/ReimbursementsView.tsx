import { ReimbursementResponse, ReimbursementStatus } from '@hopps/api-client';
import { Check, Eye, HandCoins, Pencil, RotateCcw, X } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { EmptyState } from '@/components/common/EmptyState';
import { LoadingState } from '@/components/common/LoadingState';
import { DocumentFilePreview } from '@/components/Receipts/DocumentFilePreview';
import { fmtDate } from '@/components/Transactions/format';
import Button from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { Dialog, DialogContent, DialogTitle } from '@/components/ui/Dialog';
import Emoji from '@/components/ui/Emoji';
import { Label } from '@/components/ui/Label';
import { BaseTextarea } from '@/components/ui/shadecn/BaseTextarea';
import { StatusSegments } from '@/components/ui/StatusSegments';
import TextField from '@/components/ui/TextField';
import { useDocument } from '@/hooks/queries/useDocuments';
import {
    useReimburse,
    useReimbursements,
    useRejectReimbursement,
    useReopenReimbursement,
    useUpdateReimbursementPayee,
} from '@/hooks/queries/useReimbursements';
import { useCurrency } from '@/hooks/use-currency';
import { useMediaQuery } from '@/hooks/use-media-query';
import { usePageTitle } from '@/hooks/use-page-title';
import { useToast } from '@/hooks/use-toast';
import { formatIban, isValidIban, normalizeIban } from '@/lib/iban';
import { cn } from '@/lib/utils';

const STATUSES: ReimbursementStatus[] = ['OPEN', 'REIMBURSED', 'REJECTED'];
const STATUS_STYLE: Record<ReimbursementStatus, { color: string; tint: string }> = {
    OPEN: { color: 'var(--purple-700)', tint: 'var(--accent-surface)' },
    REIMBURSED: { color: 'var(--positive)', tint: 'color-mix(in srgb, var(--positive) 12%, transparent)' },
    REJECTED: { color: 'var(--negative)', tint: 'color-mix(in srgb, var(--negative) 12%, transparent)' },
};
const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const inputCls =
    'h-10 w-full rounded-xl border border-border-soft bg-[var(--background-secondary)] px-3.5 text-[14px] text-foreground focus:border-primary focus:outline-none focus:ring-[3px] focus:ring-[var(--accent-surface)]';

function today(): string {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

type DialogState = { kind: 'reimburse' | 'reject' | 'payee'; item: ReimbursementResponse } | null;

/** The receipt's file (image or PDF), loaded through the receipt itself. */
function ReceiptPreview({ documentId, onClose }: { documentId: number; onClose?: () => void }) {
    const { data: doc } = useDocument(documentId, { poll: false });
    if (!doc) return <LoadingState className="flex-1" />;
    return <DocumentFilePreview doc={doc} onClose={onClose} />;
}

function ReimbursementRow({
    item,
    selected,
    onSelect,
    onAction,
}: {
    item: ReimbursementResponse;
    selected: boolean;
    onSelect: () => void;
    onAction: (kind: 'reimburse' | 'reject' | 'payee') => void;
}) {
    const { t } = useTranslation();
    const { format } = useCurrency();
    const { toast } = useToast();
    const reopen = useReopenReimbursement();
    const status = item.status ?? 'OPEN';

    const handleReopen = async () => {
        try {
            await reopen.mutateAsync(item.documentId!);
        } catch {
            toast({ title: t('reimbursements.errors.generic'), variant: 'error' });
        }
    };

    return (
        <div
            className={cn(
                'cursor-pointer rounded-2xl border bg-[var(--background-secondary)] p-4 shadow-card transition-colors',
                selected ? 'border-primary ring-[3px] ring-[var(--accent-surface)]' : 'border-border-soft hover:border-[var(--border-strong,var(--primary))]'
            )}
            data-testid="reimbursement-row"
            onClick={onSelect}
        >
            <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                        <span className="truncate font-semibold">{item.documentName || item.fileName || t('reimbursements.unnamed')}</span>
                        <span
                            className="rounded-full px-2 py-0.5 text-xs font-semibold"
                            style={{ color: STATUS_STYLE[status].color, background: STATUS_STYLE[status].tint }}
                        >
                            {t(`reimbursements.status.${status}`)}
                        </span>
                    </div>
                    <div className="mt-1 flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted-foreground">
                        {item.bommelName && (
                            <span>
                                {item.bommelEmoji && <Emoji emoji={item.bommelEmoji} className="mr-1" />}
                                {item.bommelName}
                            </span>
                        )}
                        <span>{t('reimbursements.submittedBy', { name: item.submittedBy, date: fmtDate(item.submittedAt) })}</span>
                    </div>
                </div>
                <div className="text-right text-lg font-semibold tabular-nums">
                    {item.total != null ? format(Math.abs(item.total), { currency: item.currencyCode }) : '—'}
                </div>
            </div>

            <dl className="mt-3 grid gap-x-6 gap-y-1 text-sm sm:grid-cols-[auto_1fr]">
                <dt className="text-muted-foreground">{t('reimbursements.payee')}</dt>
                <dd>{item.payeeName || <span className="text-muted-foreground">{t('reimbursements.payeeMissing')}</span>}</dd>
                {item.canDecide && (
                    <>
                        <dt className="text-muted-foreground">{t('reimbursements.iban')}</dt>
                        <dd className="font-mono">{item.iban ? formatIban(item.iban) : <span className="font-sans text-muted-foreground">—</span>}</dd>
                    </>
                )}
                {item.uploaderComment && (
                    <>
                        <dt className="text-muted-foreground">{t('reimbursements.comment')}</dt>
                        <dd className="whitespace-pre-line">{item.uploaderComment}</dd>
                    </>
                )}
                {status === 'REIMBURSED' && (
                    <>
                        <dt className="text-muted-foreground">{t('reimbursements.reimbursedOn')}</dt>
                        <dd>{t('reimbursements.decidedOnBy', { date: fmtDate(item.reimbursedOn), name: item.decidedBy })}</dd>
                    </>
                )}
                {status === 'REJECTED' && (
                    <>
                        <dt className="text-muted-foreground">{t('reimbursements.rejectReason')}</dt>
                        <dd>
                            {item.rejectReason}{' '}
                            <span className="text-muted-foreground">
                                ({t('reimbursements.decidedOnBy', { date: fmtDate(item.decidedAt), name: item.decidedBy })})
                            </span>
                        </dd>
                    </>
                )}
            </dl>

            <div className="mt-4 flex flex-wrap gap-2" onClick={(e) => e.stopPropagation()}>
                <Button size="sm" variant="outline" onClick={onSelect}>
                    <Eye className="mr-1 h-4 w-4" />
                    {t('reimbursements.actions.viewReceipt')}
                </Button>
                {item.canDecide &&
                    (status === 'OPEN' ? (
                        <>
                            <Button size="sm" onClick={() => onAction('reimburse')}>
                                <Check className="mr-1 h-4 w-4" />
                                {t('reimbursements.actions.reimburse')}
                            </Button>
                            <Button size="sm" variant="outline" onClick={() => onAction('payee')}>
                                <Pencil className="mr-1 h-4 w-4" />
                                {t('reimbursements.actions.editPayee')}
                            </Button>
                            <Button size="sm" variant="outline" onClick={() => onAction('reject')}>
                                <X className="mr-1 h-4 w-4" />
                                {t('reimbursements.actions.reject')}
                            </Button>
                        </>
                    ) : (
                        <Button size="sm" variant="outline" onClick={handleReopen} disabled={reopen.isPending}>
                            <RotateCcw className="mr-1 h-4 w-4" />
                            {t('reimbursements.actions.reopen')}
                        </Button>
                    ))}
            </div>
        </div>
    );
}

function ReimburseDialog({ item, onClose }: { item: ReimbursementResponse; onClose: () => void }) {
    const { t } = useTranslation();
    const { toast } = useToast();
    const reimburse = useReimburse();
    const [date, setDate] = useState(today());

    const confirm = async () => {
        try {
            await reimburse.mutateAsync({ documentId: item.documentId!, reimbursedOn: date || undefined });
            onClose();
        } catch {
            toast({ title: t('reimbursements.errors.generic'), variant: 'error' });
        }
    };

    return (
        <ConfirmDialog
            open
            onOpenChange={(open) => !open && onClose()}
            title={t('reimbursements.reimburseDialog.title')}
            description={t('reimbursements.reimburseDialog.description', { name: item.payeeName || item.submittedBy })}
            confirmLabel={t('reimbursements.actions.reimburse')}
            cancelLabel={t('common.cancel')}
            onConfirm={confirm}
            loading={reimburse.isPending}
        >
            <div className="grid gap-1.5">
                <Label htmlFor="reimbursed-on">{t('reimbursements.reimbursedOn')}</Label>
                <input id="reimbursed-on" type="date" value={date} max={today()} onChange={(e) => setDate(e.target.value)} className={inputCls} />
            </div>
        </ConfirmDialog>
    );
}

function RejectDialog({ item, onClose }: { item: ReimbursementResponse; onClose: () => void }) {
    const { t } = useTranslation();
    const { toast } = useToast();
    const reject = useRejectReimbursement();
    const [reason, setReason] = useState('');

    const confirm = async () => {
        if (!reason.trim()) return;
        try {
            await reject.mutateAsync({ documentId: item.documentId!, reason: reason.trim() });
            onClose();
        } catch {
            toast({ title: t('reimbursements.errors.generic'), variant: 'error' });
        }
    };

    return (
        <ConfirmDialog
            open
            onOpenChange={(open) => !open && onClose()}
            title={t('reimbursements.rejectDialog.title')}
            description={t('reimbursements.rejectDialog.description')}
            confirmLabel={t('reimbursements.actions.reject')}
            cancelLabel={t('common.cancel')}
            onConfirm={confirm}
            destructive
            loading={reject.isPending}
        >
            <div className="grid gap-1.5">
                <Label htmlFor="reject-reason">{t('reimbursements.rejectReason')}</Label>
                <BaseTextarea id="reject-reason" value={reason} maxLength={2000} rows={3} onChange={(e) => setReason(e.target.value)} />
            </div>
        </ConfirmDialog>
    );
}

function PayeeDialog({ item, onClose }: { item: ReimbursementResponse; onClose: () => void }) {
    const { t } = useTranslation();
    const { toast } = useToast();
    const update = useUpdateReimbursementPayee();
    const [payeeName, setPayeeName] = useState(item.payeeName ?? '');
    const [iban, setIban] = useState(item.iban ? formatIban(item.iban) : '');
    const [email, setEmail] = useState(item.email ?? '');
    const ibanInvalid = iban.trim() !== '' && !isValidIban(iban);
    const emailInvalid = email.trim() !== '' && !EMAIL.test(email.trim());

    const confirm = async () => {
        if (ibanInvalid || emailInvalid) return;
        try {
            await update.mutateAsync({
                documentId: item.documentId!,
                payeeName: payeeName.trim() || undefined,
                iban: iban.trim() ? normalizeIban(iban) : undefined,
                email: email.trim() || undefined,
            });
            onClose();
        } catch {
            toast({ title: t('reimbursements.errors.generic'), variant: 'error' });
        }
    };

    return (
        <ConfirmDialog
            open
            onOpenChange={(open) => !open && onClose()}
            title={t('reimbursements.payeeDialog.title')}
            confirmLabel={t('common.save')}
            cancelLabel={t('common.cancel')}
            onConfirm={confirm}
            loading={update.isPending}
        >
            <div className="space-y-4">
                <TextField label={t('reimbursements.payee')} value={payeeName} maxLength={255} onValueChange={setPayeeName} />
                <TextField
                    label={t('reimbursements.iban')}
                    value={iban}
                    maxLength={42}
                    error={ibanInvalid ? t('publicUpload.reimbursement.ibanInvalid') : undefined}
                    onValueChange={setIban}
                />
                <TextField
                    label={t('reimbursements.email')}
                    value={email}
                    maxLength={255}
                    error={emailInvalid ? t('publicUpload.reimbursement.emailInvalid') : undefined}
                    onValueChange={setEmail}
                />
            </div>
        </ConfirmDialog>
    );
}

/**
 * Receipts someone paid out of their own pocket (Auslagen) and where their reimbursement stands. Whoever is responsible
 * for the receipt's bommel, or keeps the books, reimburses or rejects them here.
 */
export function ReimbursementsView() {
    const { t } = useTranslation();
    usePageTitle(t('reimbursements.title'));
    const { data: reimbursements = [], isLoading } = useReimbursements();
    const [selected, setSelected] = useState<ReimbursementStatus[]>(['OPEN']);
    const [dialog, setDialog] = useState<DialogState>(null);
    // Desktop: the selected receipt sits next to the list. Narrow screens: it opens in a dialog on request.
    const wide = useMediaQuery('(min-width: 1024px)');
    const [previewId, setPreviewId] = useState<number | null>(null);

    const shown = reimbursements.filter((r) => selected.length === 0 || selected.includes(r.status ?? 'OPEN'));
    const segments = STATUSES.map((status) => ({
        id: status,
        label: t(`reimbursements.status.${status}`),
        count: reimbursements.filter((r) => r.status === status).length,
        ...STATUS_STYLE[status],
    }));
    const previewed = shown.find((r) => r.documentId === previewId) ?? (wide ? shown[0] : undefined);
    const toggle = (status: ReimbursementStatus) => setSelected((prev) => (prev.includes(status) ? prev.filter((s) => s !== status) : [...prev, status]));

    return (
        <div className="flex max-w-screen-2xl flex-col gap-6">
            <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
                <p className="text-sm text-muted-foreground">{t('reimbursements.subtitle')}</p>
                <StatusSegments segments={segments} selected={selected} onToggle={toggle} ariaLabel={t('reimbursements.filter')} />
            </div>

            {isLoading ? (
                <LoadingState size="lg" className="py-12" />
            ) : shown.length === 0 ? (
                <EmptyState title={t('reimbursements.empty.title')} description={t('reimbursements.empty.description')} icon={HandCoins} />
            ) : (
                <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
                    <div className="space-y-3">
                        {shown.map((item) => (
                            <ReimbursementRow
                                key={item.documentId}
                                item={item}
                                selected={wide && previewed?.documentId === item.documentId}
                                onSelect={() => setPreviewId(item.documentId ?? null)}
                                onAction={(kind) => setDialog({ kind, item })}
                            />
                        ))}
                    </div>
                    {wide && previewed?.documentId != null && (
                        <div className="sticky top-4 flex h-[calc(100vh-8rem)] self-start" data-testid="reimbursement-receipt-preview">
                            <ReceiptPreview documentId={previewed.documentId} />
                        </div>
                    )}
                </div>
            )}

            {!wide && (
                <Dialog open={previewed?.documentId != null} onOpenChange={(open) => !open && setPreviewId(null)}>
                    <DialogContent className="flex h-[85vh] max-w-3xl flex-col p-2">
                        <DialogTitle className="sr-only">{t('reimbursements.actions.viewReceipt')}</DialogTitle>
                        {previewed?.documentId != null && <ReceiptPreview documentId={previewed.documentId} onClose={() => setPreviewId(null)} />}
                    </DialogContent>
                </Dialog>
            )}

            {dialog?.kind === 'reimburse' && <ReimburseDialog item={dialog.item} onClose={() => setDialog(null)} />}
            {dialog?.kind === 'reject' && <RejectDialog item={dialog.item} onClose={() => setDialog(null)} />}
            {dialog?.kind === 'payee' && <PayeeDialog item={dialog.item} onClose={() => setDialog(null)} />}
        </div>
    );
}

export default ReimbursementsView;
