import { Search } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';

import { fetchOrganizations } from '@/features/organizations/api';
import { formatNumber } from '@/features/organizations/format';
import OrganizationsTable, { type SortDir, type SortKey } from '@/features/organizations/OrganizationsTable';
import OrganizationsTableSkeleton from '@/features/organizations/OrganizationsTableSkeleton';
import type { AdminOrganizationRow } from '@/features/organizations/types';
import { useOpenOrganization } from '@/features/organizations/useOpenOrganization';

/** Sortable value of one column. Dates become timestamps so they compare chronologically. */
function sortValue(row: AdminOrganizationRow, key: SortKey): number | string | null {
    if (key === 'lastActivityAt' || key === 'createdAt') {
        const iso = row[key];
        return iso === null ? null : Date.parse(iso);
    }
    return row[key];
}

/**
 * Compares one sort key in the given direction. Nulls ("Nie", no date) always sort last, so the
 * direction is applied here instead of reversing the sorted list, which would move them to the top.
 */
function compare(a: AdminOrganizationRow, b: AdminOrganizationRow, key: SortKey, dir: SortDir): number {
    const av = sortValue(a, key);
    const bv = sortValue(b, key);
    if (av === null && bv === null) return 0;
    if (av === null) return 1;
    if (bv === null) return -1;
    const order = typeof av === 'number' && typeof bv === 'number' ? av - bv : String(av).localeCompare(String(bv));
    return dir === 'asc' ? order : -order;
}

export default function OrganizationsView() {
    const { t } = useTranslation();
    const navigate = useNavigate();
    const [rows, setRows] = useState<AdminOrganizationRow[] | null>(null);
    const [failed, setFailed] = useState(false);
    const [query, setQuery] = useState('');
    const [sortKey, setSortKey] = useState<SortKey>('lastActivityAt');
    const [sortDir, setSortDir] = useState<SortDir>('desc');
    const { open: openOrganization, openingId, error: openError } = useOpenOrganization();

    useEffect(() => {
        let cancelled = false;
        fetchOrganizations()
            .then((page) => !cancelled && setRows(page.rows))
            .catch((e) => {
                console.error('Failed to load organizations:', e);
                if (!cancelled) setFailed(true);
            });
        return () => {
            cancelled = true;
        };
    }, []);

    const handleSort = (key: SortKey) => {
        if (key === sortKey) {
            setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
        } else {
            setSortKey(key);
            // Text defaults A→Z; counts and dates default high/newest first.
            setSortDir(key === 'name' ? 'asc' : 'desc');
        }
    };

    const visible = useMemo(() => {
        if (!rows) return null;
        const q = query.trim().toLowerCase();
        const filtered = q
            ? rows.filter((r) => r.name.toLowerCase().includes(q) || r.slug.toLowerCase().includes(q) || (r.contactEmail?.toLowerCase().includes(q) ?? false))
            : rows;
        return [...filtered].sort((a, b) => compare(a, b, sortKey, sortDir));
    }, [rows, query, sortKey, sortDir]);

    const subtitle =
        visible === null ? t('organizations.subtitle') : t('organizations.count', { count: visible.length, formatted: formatNumber(visible.length) });

    return (
        <div className="fade-up">
            {/* PageHeader */}
            <div className="flex items-start justify-between gap-5 mb-[22px] flex-wrap">
                <div>
                    <h1 className="text-[27px] font-extrabold text-ink">{t('organizations.title')}</h1>
                    <p className="text-[14.5px] text-ink-2 mt-[5px]">{subtitle}</p>
                </div>
            </div>

            {/* Toolbar */}
            <div className="flex items-center gap-2.5 mb-3.5 flex-wrap">
                <div className="relative flex-1 min-w-[220px]">
                    <Search size={17} className="absolute left-3 top-1/2 -translate-y-1/2 text-ink-3 pointer-events-none" />
                    <input
                        className="input input--prefix"
                        placeholder={t('organizations.searchPlaceholder')}
                        value={query}
                        onChange={(e) => setQuery(e.target.value)}
                    />
                </div>
            </div>

            {openError && (
                <p role="alert" className="mb-3.5 text-[13.5px] text-neg-ink">
                    {openError}
                </p>
            )}

            {failed ? (
                <div className="card card--flat p-10 text-center">
                    <p className="text-[13.5px] text-neg-ink">{t('organizations.loadError')}</p>
                </div>
            ) : visible === null ? (
                <OrganizationsTableSkeleton />
            ) : visible.length === 0 ? (
                <div className="card card--flat px-6 py-14 text-center flex flex-col items-center gap-2">
                    <Search size={30} className="text-ink-3" strokeWidth={1.7} />
                    <p className="text-[15px] font-bold text-ink">{t('organizations.emptyTitle')}</p>
                    <p className="text-[13.5px] text-ink-2">{t('organizations.emptyText')}</p>
                </div>
            ) : (
                <OrganizationsTable
                    rows={visible}
                    sortKey={sortKey}
                    sortDir={sortDir}
                    onSort={handleSort}
                    onRowClick={(row) => navigate(`/organizations/${row.id}`)}
                    onOpen={(row) => void openOrganization(row.id)}
                    openingId={openingId}
                />
            )}
        </div>
    );
}
