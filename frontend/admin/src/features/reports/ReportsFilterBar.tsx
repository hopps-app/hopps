import { RotateCcw, Search, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { hasFilters } from './filters';
import { LISTED_TYPES, REPORT_STATUSES, type ReportFilters, type ReportStatus, type ReportType } from './types';

import { formatNumber } from '@/features/organizations/format';

type ReportsFilterBarProps = {
    filters: ReportFilters;
    /** Reports per type under the other filters, for the chips. */
    typeCounts: Partial<Record<ReportType, number>>;
    onChange: (filters: ReportFilters) => void;
};

/** Status tabs, type chips and the search for a Verein. Topic and days show up as chips once a matrix cell set them. */
export default function ReportsFilterBar({ filters, typeCounts, onChange }: ReportsFilterBarProps) {
    const { t } = useTranslation();
    const [org, setOrg] = useState(filters.org ?? '');

    // The address can change the filter (back button, reset), so the field follows it. What the person typed is
    // left alone while it already matches, so a space in the middle of a name stays.
    const [seenOrg, setSeenOrg] = useState(filters.org);
    if (filters.org !== seenOrg) {
        setSeenOrg(filters.org);
        if ((filters.org ?? '') !== org.trim()) setOrg(filters.org ?? '');
    }

    // The search waits for a pause in typing, so each key does not ask the backend.
    useEffect(() => {
        const trimmed = org.trim();
        if (trimmed === (filters.org ?? '')) return;
        const timer = setTimeout(() => onChange({ ...filters, org: trimmed || undefined }), 300);
        return () => clearTimeout(timer);
    }, [org, filters, onChange]);

    const chipTypes: ReportType[] = [...LISTED_TYPES, 'QUESTION'];
    const total = chipTypes.reduce((sum, type) => sum + (typeCounts[type] ?? 0), 0);
    const set = (patch: Partial<ReportFilters>) => onChange({ ...filters, ...patch });
    const statusTabs: { value: ReportStatus | undefined; label: string }[] = [
        { value: undefined, label: t('reports.status.all') },
        ...REPORT_STATUSES.map((status) => ({ value: status, label: t(`reports.status.${status}`) })),
    ];

    return (
        <div className="px-[22px] pt-[18px] pb-3.5 border-b border-line">
            <div className="flex items-center justify-between gap-3 flex-wrap">
                <h3 className="text-[17px] font-extrabold">{t('reports.list.title')}</h3>
                <div className="seg" role="group" aria-label={t('reports.filter.status')}>
                    {statusTabs.map((tab) => (
                        <button key={tab.label} type="button" className={filters.status === tab.value ? 'on' : ''} onClick={() => set({ status: tab.value })}>
                            {tab.label}
                        </button>
                    ))}
                </div>
            </div>

            <div className="flex gap-2 mt-3.5 flex-wrap items-center">
                <button type="button" className={`chip ${filters.type === undefined ? 'chip--on' : ''}`} onClick={() => set({ type: undefined })}>
                    {t('reports.filter.allTypes')} <span className="tnum opacity-75">{formatNumber(total)}</span>
                </button>
                {chipTypes.map((type) => (
                    <button key={type} type="button" className={`chip ${filters.type === type ? 'chip--on' : ''}`} onClick={() => set({ type })}>
                        {t(`reports.typesPlural.${type}`)} <span className="tnum opacity-75">{formatNumber(typeCounts[type] ?? 0)}</span>
                    </button>
                ))}
                {filters.topic && (
                    <button type="button" className="chip chip--on" onClick={() => set({ topic: undefined })} aria-label={t('reports.filter.removeTopic')}>
                        {t(`reports.topics.${filters.topic}`)} <X size={14} aria-hidden="true" />
                    </button>
                )}
                {filters.days && (
                    <button type="button" className="chip chip--on" onClick={() => set({ days: undefined })} aria-label={t('reports.filter.removeDays')}>
                        {t('reports.filter.days', { count: filters.days })} <X size={14} aria-hidden="true" />
                    </button>
                )}
                {hasFilters(filters) && (
                    <button
                        type="button"
                        className="inline-flex items-center gap-1.5 text-[13px] font-bold text-pp-ink hover:underline cursor-pointer"
                        onClick={() => onChange({})}
                    >
                        <RotateCcw size={14} aria-hidden="true" />
                        {t('reports.filter.reset')}
                    </button>
                )}

                <label className="relative ml-auto min-w-[240px] flex-[0_1_280px] block">
                    <span className="sr-only">{t('reports.filter.searchLabel')}</span>
                    <Search size={16} className="absolute left-[13px] top-1/2 -translate-y-1/2 text-ink-3 pointer-events-none" aria-hidden="true" />
                    <input
                        className="input rounded-[var(--r-sm)]"
                        type="search"
                        placeholder={t('reports.filter.searchPlaceholder')}
                        value={org}
                        onChange={(e) => setOrg(e.target.value)}
                        style={{ padding: '9px 14px 9px 36px', fontSize: '13.5px' }}
                    />
                </label>
            </div>
        </div>
    );
}
