import { ArrowRight, History, MessageCircleReply, Monitor, Image, Trash2, User, X } from 'lucide-react';
import type { ReactNode } from 'react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import AnswerPanel from './AnswerPanel';
import { changeReportStatus, fetchAttachment, fetchReport, removeReport } from './api';
import ReportStatusBadge from './ReportStatusBadge';
import ReportStatusMenu from './ReportStatusMenu';
import type { ReportAnswer, ReportAttachment, ReportDetail, ReportStatus } from './types';

import Button from '@/components/ui/Button';
import { fetchFaq } from '@/features/faq/api';
import type { FaqEntry } from '@/features/faq/types';
import { formatDate, formatRelative } from '@/features/organizations/format';

type ReportDrawerProps = {
    reportId: string;
    onClose: () => void;
    /** Called after the status changed or the report was deleted, so the list can reload. */
    onChanged: () => void;
};

/** Footer buttons of the SPA drawers: 42 px high, 14.5 px bold text. */
const FOOTER_BUTTON = 'h-[42px] gap-2 rounded-[10px] px-5 text-[14.5px] font-bold';

/** The metadata of the browser the report came from, as label and value pairs. */
function metaEntries(clientMeta: string | null): [string, string][] {
    if (!clientMeta) return [];
    try {
        const parsed: unknown = JSON.parse(clientMeta);
        if (parsed && typeof parsed === 'object') {
            return Object.entries(parsed as Record<string, unknown>).map(([key, value]) => [key, typeof value === 'string' ? value : JSON.stringify(value)]);
        }
    } catch {
        // Not JSON: shown as it is below
    }
    return [['', clientMeta]];
}

/** Side drawer with everything about one report: contact, screenshots, status with history, and delete. */
export default function ReportDrawer({ reportId, onClose, onChanged }: ReportDrawerProps) {
    const { t, i18n } = useTranslation();
    const [report, setReport] = useState<ReportDetail | null>(null);
    const [loadFailed, setLoadFailed] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [confirmDelete, setConfirmDelete] = useState(false);
    // A FAQ drawer is open on top: this one stays as it is until it closes
    const [nested, setNested] = useState(false);

    useEffect(() => {
        let cancelled = false;
        fetchReport(reportId)
            .then((loaded) => !cancelled && setReport(loaded))
            .catch((e) => {
                console.error('Failed to load report:', e);
                if (!cancelled) setLoadFailed(true);
            });
        return () => {
            cancelled = true;
        };
    }, [reportId]);

    useEffect(() => {
        const onKey = (e: KeyboardEvent) => e.key === 'Escape' && !busy && !nested && onClose();
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [onClose, busy, nested]);

    const handleStatus = async (status: ReportStatus) => {
        setBusy(true);
        setError(null);
        try {
            setReport(await changeReportStatus(reportId, status));
            onChanged();
        } catch (e) {
            console.error('Failed to change the status:', e);
            setError(t('reports.drawer.statusError'));
        } finally {
            setBusy(false);
        }
    };

    const handleDelete = async () => {
        setBusy(true);
        setError(null);
        try {
            await removeReport(reportId);
            onChanged();
            onClose();
        } catch (e) {
            console.error('Failed to delete the report:', e);
            setError(t('reports.drawer.deleteError'));
            setBusy(false);
        }
    };

    const handleAnswered = (answered: ReportDetail) => {
        setReport(answered);
        onChanged();
    };

    const [now] = useState(Date.now);
    const meta = report ? metaEntries(report.clientMeta) : [];

    return (
        <>
            <div className="scrim" onClick={() => !busy && !nested && onClose()} />
            <aside className="drawer" role="dialog" aria-modal="true" aria-label={report?.title ?? t('reports.drawer.title')}>
                <div className="sticky top-0 z-10 flex items-center justify-between border-b border-line px-6 py-5 [background:var(--bg)]">
                    <div className="eyebrow">{t('reports.drawer.title')}</div>
                    <button
                        type="button"
                        className="grid h-10 w-10 place-items-center rounded-[10px] border border-line bg-surface text-ink-2 transition-colors hover:border-line-2 hover:text-ink"
                        aria-label={t('common.close')}
                        title={t('common.close')}
                        disabled={busy}
                        onClick={onClose}
                    >
                        <X size={18} />
                    </button>
                </div>

                {loadFailed ? (
                    <p className="p-6 text-[13.5px] text-neg-ink">{t('reports.drawer.loadError')}</p>
                ) : !report ? (
                    <div className="flex justify-center py-16">
                        <span className="spinner" />
                    </div>
                ) : (
                    <div className="flex-1 p-6">
                        <div className="flex items-start justify-between gap-3">
                            <h2 className="text-[20px] font-extrabold tracking-[-0.02em] text-ink">{report.title}</h2>
                            <ReportStatusMenu status={report.status} reportTitle={report.title} disabled={busy} onChange={handleStatus} />
                        </div>
                        <DetailCard
                            className="mt-4"
                            rows={[
                                [t('reports.drawer.type'), t(`reports.types.${report.type}`)],
                                [t('reports.drawer.topic'), t(`reports.topics.${report.topic}`)],
                                [t('reports.drawer.source'), t(`reports.source.${report.source}`)],
                            ]}
                            footer={
                                <div className="flex flex-col gap-1.5 py-[13px]">
                                    <span className="text-[13.5px] font-semibold text-ink-2">
                                        {report.type === 'QUESTION' ? t('reports.drawer.original') : t('reports.drawer.description')}
                                    </span>
                                    <p className="whitespace-pre-wrap text-[14px] leading-relaxed text-ink">{report.description}</p>
                                </div>
                            }
                        />

                        {report.type === 'QUESTION' && report.answer && (
                            <Section icon={<MessageCircleReply size={14} />} title={t('reports.answer.title')}>
                                <AnswerShown report={report} answer={report.answer} />
                            </Section>
                        )}

                        <Section icon={<User size={14} />} title={t('reports.drawer.contact')}>
                            <DetailCard
                                rows={[
                                    [t('reports.drawer.name'), report.reporterName],
                                    [t('reports.drawer.verein'), report.reporterOrgName],
                                    [t('reports.drawer.email'), report.reporterEmail],
                                    [t('reports.drawer.sent'), formatDate(report.createdAt)],
                                ]}
                            />
                        </Section>

                        {report.attachments.length > 0 && (
                            <Section icon={<Image size={14} />} title={t('reports.drawer.screenshots')}>
                                <div className="grid grid-cols-2 gap-3">
                                    {report.attachments.map((attachment) => (
                                        <Screenshot key={attachment.id} reportId={report.id} attachment={attachment} />
                                    ))}
                                </div>
                            </Section>
                        )}

                        {meta.length > 0 && (
                            <Section icon={<Monitor size={14} />} title={t('reports.drawer.client')}>
                                <DetailCard rows={meta.map(([key, value]) => [key, value])} />
                            </Section>
                        )}

                        <Section icon={<History size={14} />} title={t('reports.drawer.history')}>
                            {report.history.length === 0 ? (
                                <p className="text-[13.5px] text-ink-2">{t('reports.drawer.noHistory')}</p>
                            ) : (
                                <div className="card px-[18px] py-1.5">
                                    {[...report.history]
                                        .sort((a, b) => b.changedAt.localeCompare(a.changedAt))
                                        .map((change) => (
                                            <div
                                                key={change.changedAt + change.toStatus}
                                                className="flex flex-col gap-1.5 border-b border-line py-[13px] last:border-b-0"
                                            >
                                                <div className="flex flex-wrap items-center gap-2">
                                                    {change.fromStatus ? (
                                                        <ReportStatusBadge status={change.fromStatus} />
                                                    ) : (
                                                        <span className="badge badge--neutral">{t('reports.drawer.created')}</span>
                                                    )}
                                                    <ArrowRight size={14} className="text-ink-3" />
                                                    <ReportStatusBadge status={change.toStatus} />
                                                </div>
                                                <span className="text-[13px] text-ink-2">
                                                    {change.changedBy} · {formatRelative(change.changedAt, i18n.language, now)}
                                                </span>
                                            </div>
                                        ))}
                                </div>
                            )}
                        </Section>
                    </div>
                )}

                {report && (
                    <div
                        className="sticky bottom-0 px-6 py-4 flex items-center gap-2.5"
                        style={{ background: 'var(--bg)', borderTop: '1px solid var(--line)' }}
                    >
                        {confirmDelete ? (
                            <Button variant="destructive" className={FOOTER_BUTTON} disabled={busy} onClick={handleDelete}>
                                {t('reports.drawer.deleteConfirm')}
                            </Button>
                        ) : (
                            <Button
                                variant="ghost"
                                className={`${FOOTER_BUTTON} px-4 text-neg-ink hover:bg-neg-bg hover:text-neg-ink`}
                                disabled={busy}
                                onClick={() => setConfirmDelete(true)}
                            >
                                <Trash2 />
                                {t('reports.drawer.delete')}
                            </Button>
                        )}
                        {error && <span className="text-[13px] text-neg-ink">{error}</span>}
                        <div className="flex-1" />
                        {report.type === 'QUESTION' && <AnswerPanel report={report} onAnswered={handleAnswered} onNested={setNested} />}
                    </div>
                )}
            </aside>
        </>
    );
}

/** How a question was answered: the FAQ entry as it is now, or the text only for this person. */
function AnswerShown({ report, answer }: { report: ReportDetail; answer: ReportAnswer }) {
    const { t } = useTranslation();
    const [entry, setEntry] = useState<FaqEntry | null>(null);

    useEffect(() => {
        const id = answer.faqEntryId;
        if (!id) return;
        let cancelled = false;
        fetchFaq({})
            .then((all) => !cancelled && setEntry(all.find((candidate) => candidate.id === id) ?? null))
            .catch((e) => console.error('Failed to load the FAQ entry:', e));
        return () => {
            cancelled = true;
        };
    }, [answer.faqEntryId, report.id]);

    return (
        <div className="card px-[18px] py-1.5">
            <div className="flex flex-col gap-1.5 py-[13px]">
                <span className="text-[13.5px] font-semibold text-ink-2">{answer.faqEntryId ? t('reports.answer.byEntry') : t('reports.answer.byText')}</span>
                {answer.faqEntryId ? (
                    entry && (
                        <>
                            <span className="text-[14px] font-bold text-ink">{entry.question}</span>
                            <p className="whitespace-pre-wrap text-[14px] leading-relaxed text-ink">{entry.answerDe}</p>
                        </>
                    )
                ) : (
                    <p className="whitespace-pre-wrap text-[14px] leading-relaxed text-ink">{answer.text}</p>
                )}
            </div>
        </div>
    );
}

function Section({ icon, title, children }: { icon: ReactNode; title: string; children: ReactNode }) {
    return (
        <section className="mt-6">
            <div className="eyebrow mb-[11px] flex items-center gap-[7px]">
                {icon}
                {title}
            </div>
            {children}
        </section>
    );
}

/** Label and value rows in a card, like the detail card of the SPA drawers. */
function DetailCard({ rows, className = '', footer }: { rows: [string, string | null][]; className?: string; footer?: ReactNode }) {
    return (
        <div className={`card px-[18px] py-1.5 ${className}`}>
            {rows.map(([label, value], index) => (
                <div key={label + index} className="flex items-center justify-between gap-4 border-b border-line py-[13px] last:border-b-0">
                    <span className="text-[13.5px] font-semibold text-ink-2">{label}</span>
                    <span className="min-w-0 break-words text-right text-[14px] font-bold text-ink">
                        {value ?? <span className="font-normal text-ink-3">{'·'}</span>}
                    </span>
                </div>
            ))}
            {footer}
        </div>
    );
}

/** One screenshot. The route needs the bearer token, so the image is loaded through the client and shown from memory. */
function Screenshot({ reportId, attachment }: { reportId: string; attachment: ReportAttachment }) {
    const { t } = useTranslation();
    const [url, setUrl] = useState<string | null>(null);
    const [failed, setFailed] = useState(false);

    useEffect(() => {
        let cancelled = false;
        let objectUrl: string | null = null;
        fetchAttachment(reportId, attachment.id)
            .then((blob) => {
                if (cancelled) return;
                objectUrl = URL.createObjectURL(blob);
                setUrl(objectUrl);
            })
            .catch((e) => {
                console.error('Failed to load the screenshot:', e);
                if (!cancelled) setFailed(true);
            });
        return () => {
            cancelled = true;
            if (objectUrl) URL.revokeObjectURL(objectUrl);
        };
    }, [reportId, attachment.id]);

    if (failed) return <p className="text-[13px] text-neg-ink">{t('reports.drawer.screenshotError')}</p>;
    if (!url) {
        return (
            <div className="grid place-items-center rounded-[10px] bg-surface-3 aspect-[4/3]">
                <span className="spinner" />
            </div>
        );
    }
    return (
        <a href={url} target="_blank" rel="noreferrer" className="block rounded-[10px] overflow-hidden border border-line">
            <img src={url} alt={t('reports.drawer.screenshotAlt')} width={attachment.width} height={attachment.height} className="w-full h-auto block" />
        </a>
    );
}
