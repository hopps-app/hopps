import { Building2, Mail, User } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import ReportStatusMenu from './ReportStatusMenu';
import { TYPE_STRIPE, TYPE_TONE } from './style';
import type { ReportItem, ReportsPage, ReportStatus } from './types';

import { formatNumber, formatRelative } from '@/features/organizations/format';

type ReportsTableProps = {
    page: ReportsPage;
    /** Reports whose status is being saved. */
    busyIds: ReadonlySet<string>;
    onOpen: (id: string) => void;
    onStatus: (id: string, status: ReportStatus) => void;
    onPage: (page: number) => void;
};

/** The reports as rows with the contact data, the status and paging. */
export default function ReportsTable({ page, busyIds, onOpen, onStatus, onPage }: ReportsTableProps) {
    const { t, i18n } = useTranslation();
    const [now] = useState(Date.now);
    const pages = Math.max(1, Math.ceil(page.total / page.size));

    return (
        <>
            {page.items.length === 0 ? (
                <div className="px-[22px] py-9 text-center text-[14px] text-ink-2 font-semibold">{t('reports.list.empty')}</div>
            ) : (
                <ul>
                    {page.items.map((report) => (
                        <Row
                            key={report.id}
                            report={report}
                            now={now}
                            locale={i18n.language}
                            busy={busyIds.has(report.id)}
                            onOpen={onOpen}
                            onStatus={onStatus}
                        />
                    ))}
                </ul>
            )}
            {page.total > page.size && (
                <div className="flex items-center justify-between gap-3 px-[22px] py-3.5 border-t border-line">
                    <span className="text-[13px] text-ink-2 font-semibold">
                        {t('reports.list.pageOf', { page: page.page + 1, pages: formatNumber(pages) })}
                    </span>
                    <div className="flex gap-2">
                        <button type="button" className="chip" disabled={page.page === 0} onClick={() => onPage(page.page - 1)}>
                            {t('reports.list.previous')}
                        </button>
                        <button type="button" className="chip" disabled={page.page + 1 >= pages} onClick={() => onPage(page.page + 1)}>
                            {t('reports.list.next')}
                        </button>
                    </div>
                </div>
            )}
        </>
    );
}

type RowProps = {
    report: ReportItem;
    now: number;
    locale: string;
    busy: boolean;
    onOpen: (id: string) => void;
    onStatus: (id: string, status: ReportStatus) => void;
};

function Row({ report, now, locale, busy, onOpen, onStatus }: RowProps) {
    const { t } = useTranslation();
    const anonymous = !report.reporterName && !report.reporterOrgName && !report.reporterEmail;

    return (
        <li className="grid grid-cols-[4px_minmax(0,1fr)] md:grid-cols-[4px_minmax(0,1fr)_176px] gap-[18px] py-4 pr-[22px] border-b border-line last:border-b-0">
            <span className="self-stretch rounded-r-[4px]" style={{ background: TYPE_STRIPE[report.type] }} />
            <div className="min-w-0">
                <div className="flex gap-1.5 flex-wrap items-center">
                    <span className={`badge badge--${TYPE_TONE[report.type]} text-[11.5px] px-[9px] py-[3px]`}>
                        {t(report.type === 'QUESTION' && report.status !== 'DONE' ? 'reports.types.QUESTION_OPEN' : `reports.types.${report.type}`)}
                    </span>
                    <span className="badge badge--neutral text-[11.5px] px-[9px] py-[3px]">{t(`reports.topics.${report.topic}`)}</span>
                    {report.attachmentCount > 0 && (
                        <span className="badge badge--purple text-[11.5px] px-[9px] py-[3px]">{t('reports.list.withScreenshot')}</span>
                    )}
                </div>
                <button type="button" onClick={() => onOpen(report.id)} className="block text-left text-[15px] font-bold mt-2 hover:text-pp-ink cursor-pointer">
                    {report.title}
                </button>
                <p className="text-[13.5px] text-ink-2 mt-0.5 line-clamp-2">{report.description}</p>
                <div className="flex gap-x-4 gap-y-1.5 flex-wrap items-center mt-2.5 text-[13px] font-semibold">
                    <span className="badge badge--neutral text-[11px] px-2 py-0.5">{t(`reports.source.${report.source}`)}</span>
                    {report.reporterName && (
                        <span className="inline-flex items-center gap-[5px]">
                            <User size={14} className="text-ink-3" aria-hidden="true" />
                            {report.reporterName}
                        </span>
                    )}
                    {report.reporterOrgName && (
                        <span className="inline-flex items-center gap-[5px]">
                            <Building2 size={14} className="text-ink-3" aria-hidden="true" />
                            {report.reporterOrgName}
                        </span>
                    )}
                    {report.reporterEmail && (
                        <span className="inline-flex items-center gap-[5px]">
                            <Mail size={14} className="text-ink-3" aria-hidden="true" />
                            <span className="select-all">{report.reporterEmail}</span>
                        </span>
                    )}
                    {anonymous && <span className="text-ink-3">{t('reports.list.anonymous')}</span>}
                </div>
            </div>
            <div className="col-start-2 md:col-start-3 flex md:flex-col flex-wrap md:items-end gap-2">
                <span className="tnum text-[12.5px] text-ink-2 font-semibold">{formatRelative(report.createdAt, locale, now)}</span>
                <ReportStatusMenu status={report.status} reportTitle={report.title} disabled={busy} onChange={(status) => onStatus(report.id, status)} />
            </div>
        </li>
    );
}
