import { FileQuestion, MessageSquareText } from 'lucide-react';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';

import { StateBadge } from '@/components/MyReports/StateBadge';
import { TableEmptyState } from '@/components/common';
import { DetailCard } from '@/components/Transactions/drawerParts';
import { Eyebrow } from '@/components/Transactions/Eyebrow';
import { FONT } from '@/components/Transactions/layout';
import { DrawerSkeleton } from '@/components/Transactions/TransactionsSkeleton';
import { CloseButton } from '@/components/ui/CloseButton';
import { useMyReport } from '@/hooks/queries/useMyReports';
import { cn } from '@/lib/utils';

/** Detail drawer of one report the person sent: what they wrote, its state and the answer of the team. */
export function MyReportDrawer({ reportId, onClose }: { reportId: string | null; onClose: () => void }) {
    const { t, i18n } = useTranslation();
    const open = reportId !== null;
    const { data: report, isLoading, isError } = useMyReport(reportId ?? undefined, i18n.language);

    useEffect(() => {
        if (!open) {
            return;
        }
        const onKey = (event: KeyboardEvent) => {
            if (event.key === 'Escape') onClose();
        };
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [open, onClose]);

    return (
        <>
            {/* Scrim */}
            <div
                className={cn(
                    'fixed inset-0 z-40 bg-[rgba(18,17,24,0.42)] backdrop-blur-[2px] transition-opacity duration-300',
                    open ? 'opacity-100' : 'pointer-events-none opacity-0'
                )}
                onClick={onClose}
            />

            <div
                role="dialog"
                aria-modal="true"
                aria-label={t('myReports.drawerTitle')}
                aria-hidden={!open}
                className={cn(
                    'fixed top-0 right-0 z-50 flex h-full flex-col transition-transform duration-300 ease-out',
                    open ? 'translate-x-0' : 'translate-x-full'
                )}
                style={{ width: 'var(--drawer-w)', maxWidth: '94vw', background: 'var(--drawer-bg)', boxShadow: 'var(--shadow-lg)', fontFamily: FONT }}
            >
                <div className="flex items-center justify-between border-b border-border-soft px-6 py-5" style={{ background: 'var(--drawer-bg)' }}>
                    <Eyebrow>{t('myReports.drawerTitle')}</Eyebrow>
                    <CloseButton onClick={onClose} />
                </div>

                {open && isLoading && <DrawerSkeleton />}
                {open && isError && (
                    <div className="flex-1 overflow-y-auto p-6">
                        <TableEmptyState icon={FileQuestion} title={t('myReports.notFoundTitle')} text={t('myReports.notFoundText')} />
                    </div>
                )}
                {open && report && (
                    <div className="flex-1 overflow-y-auto p-6">
                        <h2 className="m-0 text-[20px] font-extrabold leading-snug tracking-[-0.02em] text-foreground [overflow-wrap:anywhere]">
                            {report.title}
                        </h2>

                        <DetailCard
                            className="mt-[18px]"
                            rows={[
                                [t('myReports.columns.type'), t(`myReports.type.${report.type}`)],
                                [t('myReports.columns.topic'), t(`myReports.topic.${report.topic}`)],
                                [t('myReports.columns.status'), <StateBadge key="status" status={report.status} answered={report.answered} />],
                                [t('myReports.columns.date'), report.createdAt.toLocaleDateString(i18n.language)],
                            ]}
                        >
                            <div className="border-t border-border-soft py-[13px]">
                                <span className="text-[13.5px] font-semibold text-muted-foreground">{t('myReports.description')}</span>
                                <p className="mt-2 mb-0 whitespace-pre-line text-[14.5px] leading-relaxed text-foreground [overflow-wrap:anywhere]">
                                    {report.description}
                                </p>
                            </div>
                        </DetailCard>

                        {report.answer && (
                            <div className="mt-6">
                                <Eyebrow icon={<MessageSquareText size={14} />} className="mb-[11px]">
                                    {t('myReports.answer')}
                                </Eyebrow>
                                <div
                                    className="rounded-[var(--r-card)] px-[18px] py-4"
                                    style={{ background: 'var(--accent-surface)', boxShadow: 'var(--shadow-md)' }}
                                >
                                    <p className="m-0 whitespace-pre-line text-[14.5px] leading-relaxed text-foreground [overflow-wrap:anywhere]">
                                        {report.answer}
                                    </p>
                                </div>
                            </div>
                        )}
                    </div>
                )}
            </div>
        </>
    );
}
