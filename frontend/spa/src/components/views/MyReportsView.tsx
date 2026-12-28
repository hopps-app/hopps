import { CloudOff, MessageSquareText, RefreshCw } from 'lucide-react';
import { useCallback, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';

import { TableEmptyState } from '@/components/common';
import { SectionError, Skeleton } from '@/components/Dashboard/SectionState';
import { MyReportDrawer } from '@/components/MyReports/MyReportDrawer';
import { StateBadge } from '@/components/MyReports/StateBadge';
import { CARD } from '@/components/Organization/layout';
import { FONT } from '@/components/Transactions/layout';
import { DataTable, DataTableHeader, DataTableRow, HeaderCell } from '@/components/ui/DataTable';
import { InfoTooltip } from '@/components/ui/InfoTooltip';
import { SortHeader } from '@/components/ui/SortHeader';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { useMyReports } from '@/hooks/queries/useMyReports';
import { useMediaQuery } from '@/hooks/use-media-query';
import { usePageTitle } from '@/hooks/use-page-title';
import { isNetworkError } from '@/utils/errorUtils';

/** The chatbot service does not answer: the connection fails, or the proxy in front of it has nobody to ask (a 5xx). */
function isUnreachable(error: unknown): boolean {
    const status = typeof error === 'object' && error !== null && 'status' in error ? Number((error as { status: unknown }).status) : NaN;
    // A failed fetch is a TypeError in every browser, but with a different message in each.
    return error instanceof TypeError || isNetworkError(error) || status === 0 || status >= 500;
}

const MUTED = 'text-[#6B6B76] dark:text-[#A0A0AC]';

/** Wide: report, type, topic, status and date; narrow: report and status, the rest moves into the detail page. */
const GRID_WIDE = 'minmax(0, 3fr) 100px 170px 130px 110px';
const GRID_NARROW = 'minmax(0, 1fr) 130px';
const NARROW_QUERY = '(max-width: 900px)';

type SortKey = 'title' | 'createdAt';

function Page({ title, hint, children }: { title: string; hint?: string; children: React.ReactNode }) {
    return (
        <div className="flex flex-col min-h-full" style={{ fontFamily: FONT }}>
            <div className="-mx-4 sm:-mx-7 mb-[18px] px-4 sm:px-7 pt-1 pb-[18px] border-b border-[#E9E9EE] dark:border-[var(--border-soft)]">
                <div className="mx-auto w-full max-w-[1100px]">
                    <div className="flex items-center gap-2">
                        <h1 className="m-0 text-[26px] font-extrabold tracking-[-0.02em] text-[#1B1B1F] dark:text-[#F2F2F5]">{title}</h1>
                        {hint && <InfoTooltip content={hint} label={hint} size={17} />}
                    </div>
                </div>
            </div>
            <div className="mx-auto flex w-full max-w-[1100px] flex-col gap-4 pb-8">{children}</div>
        </div>
    );
}

/** Stands in for the table while it loads: rows as high as the real ones. */
function ReportsSkeleton() {
    const { t } = useTranslation();
    return (
        <div className={`${CARD} divide-y divide-[#E9E9EE] dark:divide-[var(--border-soft)]`} role="status">
            <span className="sr-only">{t('common.loading')}</span>
            {[0, 1, 2].map((row) => (
                <div key={row} className="flex flex-col gap-2 px-5 py-5">
                    <Skeleton className="h-4 w-1/2" />
                    <Skeleton className="h-3 w-3/4" />
                </div>
            ))}
        </div>
    );
}

/** What the person sent to the hopps team (bugs, wishes, complaints and forwarded questions), with the team's answers. */
export function MyReportsView() {
    const { t, i18n } = useTranslation();
    usePageTitle(t('myReports.title'));
    const [params, setParams] = useSearchParams();
    const openId = params.get('report');
    // The open report is in the address, so a reload or a shared link opens the same drawer.
    const openReport = (id: string | null) => setParams(id ? { report: id } : {}, { replace: id === null });
    const closeDrawer = useCallback(() => setParams({}, { replace: true }), [setParams]);
    const narrow = useMediaQuery(NARROW_QUERY);
    const { data: reports, isLoading, isError, error, isFetching, refetch } = useMyReports();
    const [sortBy, setSortBy] = useState<SortKey>('createdAt');
    const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');

    const sorted = useMemo(() => {
        const factor = sortDir === 'asc' ? 1 : -1;
        return [...(reports ?? [])].sort(
            (a, b) => factor * (sortBy === 'title' ? a.title.localeCompare(b.title, i18n.language) : a.createdAt.getTime() - b.createdAt.getTime())
        );
    }, [reports, sortBy, sortDir, i18n.language]);

    const sortOn = (key: SortKey) => {
        if (sortBy === key) {
            setSortDir(sortDir === 'asc' ? 'desc' : 'asc');
        } else {
            setSortBy(key);
            setSortDir(key === 'title' ? 'asc' : 'desc');
        }
    };
    const columns = narrow ? GRID_NARROW : GRID_WIDE;

    return (
        <Page title={t('myReports.title')} hint={t('myReports.note')}>
            {isLoading && <ReportsSkeleton />}
            {isError && (
                <div className={CARD} role="alert">
                    {isUnreachable(error) ? (
                        <TableEmptyState
                            icon={CloudOff}
                            title={t('myReports.unreachableTitle')}
                            text={t('myReports.unreachableText')}
                            action={
                                <BaseButton variant="outline" size="sm" className="gap-2" onClick={() => void refetch()} disabled={isFetching}>
                                    <RefreshCw className="h-4 w-4" aria-hidden="true" />
                                    {t('myReports.retry')}
                                </BaseButton>
                            }
                        />
                    ) : (
                        <SectionError error={error} onRetry={() => void refetch()} isRetrying={isFetching} className="px-6 py-10" />
                    )}
                </div>
            )}
            {reports && reports.length === 0 && (
                <div className={CARD}>
                    <TableEmptyState icon={MessageSquareText} title={t('myReports.emptyTitle')} text={t('myReports.emptyText')} />
                </div>
            )}
            {reports && reports.length > 0 && (
                <DataTable>
                    <DataTableHeader columns={columns}>
                        <SortHeader
                            label={t('myReports.columns.report')}
                            active={sortBy === 'title'}
                            direction={sortDir}
                            onClick={() => sortOn('title')}
                            variant="klar"
                        />
                        {!narrow && <HeaderCell>{t('myReports.columns.type')}</HeaderCell>}
                        {!narrow && <HeaderCell>{t('myReports.columns.topic')}</HeaderCell>}
                        <HeaderCell>{t('myReports.columns.status')}</HeaderCell>
                        {!narrow && (
                            <SortHeader
                                label={t('myReports.columns.date')}
                                active={sortBy === 'createdAt'}
                                direction={sortDir}
                                onClick={() => sortOn('createdAt')}
                                variant="klar"
                            />
                        )}
                    </DataTableHeader>
                    {sorted.map((report) => (
                        <DataTableRow key={report.id} columns={columns} highlighted={report.id === openId} onClick={() => openReport(report.id)}>
                            <span className="flex min-w-0 flex-col gap-1 py-1">
                                <span className="line-clamp-2 text-[15px] font-semibold leading-snug text-[#1B1B1F] dark:text-[#F2F2F5]">{report.title}</span>
                                {report.excerpt && report.excerpt !== report.title && (
                                    <span className={`line-clamp-2 text-[13.5px] leading-snug ${MUTED}`}>{report.excerpt}</span>
                                )}
                                {narrow && (
                                    <span className={`text-[12.5px] ${MUTED}`}>
                                        {[t(`myReports.type.${report.type}`), report.createdAt.toLocaleDateString(i18n.language)].join(' · ')}
                                    </span>
                                )}
                            </span>
                            {!narrow && <span className="text-[14px]">{t(`myReports.type.${report.type}`)}</span>}
                            {!narrow && <span className="text-[14px]">{t(`myReports.topic.${report.topic}`)}</span>}
                            <span>
                                <StateBadge status={report.status} answered={report.answered} />
                            </span>
                            {!narrow && <span className={`text-[14px] ${MUTED}`}>{report.createdAt.toLocaleDateString(i18n.language)}</span>}
                        </DataTableRow>
                    ))}
                </DataTable>
            )}
            <MyReportDrawer reportId={openId} onClose={closeDrawer} />
        </Page>
    );
}
