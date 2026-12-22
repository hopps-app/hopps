import { ExternalLink, Network, Plus } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';

import Button from '@/components/ui/Button';
import { formatDate, formatNumber } from '@/features/organizations/format';
import { useOpenVerband } from '@/features/organizations/useOpenOrganization';
import { fetchVerbaende } from '@/features/verbaende/api';
import CreateVerbandDialog from '@/features/verbaende/CreateVerbandDialog';
import { SUB_ASSOCIATIONS_ENABLED } from '@/features/verbaende/features';
import type { VerbandRow } from '@/features/verbaende/types';

/** Header and rows share one grid so the columns line up. */
/** Without sub-associations there is no column for the association above. */
const GRID = SUB_ASSOCIATIONS_ENABLED ? 'minmax(0,2.2fr) minmax(0,1.6fr) 0.8fr 0.8fr 0.9fr 40px' : 'minmax(0,3fr) 0.8fr 0.8fr 0.9fr 40px';

/**
 * Associations (Verbände): each groups organizations and further associations below it, and its managers act as owners
 * in all of them. The hopps team creates them here and opens one to appoint its managers and attach organizations.
 */
export default function VerbaendeView() {
    const { t } = useTranslation();
    const navigate = useNavigate();
    const [rows, setRows] = useState<VerbandRow[] | null>(null);
    const [failed, setFailed] = useState(false);
    const [creating, setCreating] = useState(false);
    const { open: openVerband, openingId: openingSlug, error: openError } = useOpenVerband();

    const load = useCallback(() => {
        fetchVerbaende()
            .then((r) => {
                setRows(r);
                setFailed(false);
            })
            .catch((e) => {
                console.error('Failed to load associations:', e);
                setFailed(true);
            });
    }, []);

    useEffect(load, [load]);

    const names = useMemo(() => new Map((rows ?? []).map((r) => [r.slug, r.name])), [rows]);

    return (
        <div className="fade-up">
            <div className="flex items-start justify-between gap-5 mb-[22px] flex-wrap">
                <div>
                    <h1 className="text-[27px] font-extrabold text-ink">{t('verbaende.title')}</h1>
                    <p className="text-[14.5px] text-ink-2 mt-[5px]">
                        {rows === null
                            ? t(SUB_ASSOCIATIONS_ENABLED ? 'verbaende.subtitle' : 'verbaende.subtitleFlat')
                            : t('verbaende.count', { count: rows.length, formatted: formatNumber(rows.length) })}
                    </p>
                </div>
                <Button className="px-4" disabled={rows === null} onClick={() => setCreating(true)}>
                    <Plus size={16} />
                    {t('verbaende.create.open')}
                </Button>
            </div>

            {openError && (
                <p role="alert" className="mb-3.5 text-[13.5px] text-neg-ink">
                    {openError}
                </p>
            )}

            {failed ? (
                <div className="card card--flat p-10 text-center">
                    <p className="text-[13.5px] text-neg-ink">{t('verbaende.loadError')}</p>
                </div>
            ) : rows === null ? (
                <div className="flex justify-center py-16">
                    <span className="spinner" />
                </div>
            ) : rows.length === 0 ? (
                <div className="card card--flat px-6 py-14 text-center flex flex-col items-center gap-2">
                    <Network size={30} className="text-ink-3" strokeWidth={1.7} />
                    <p className="text-[15px] font-bold text-ink">{t('verbaende.emptyTitle')}</p>
                    <p className="text-[13.5px] text-ink-2 max-w-[420px]">{t('verbaende.emptyText')}</p>
                </div>
            ) : (
                <div className="card overflow-hidden">
                    <div
                        className="grid items-center px-5 py-3.5 uppercase tracking-wider text-xs font-bold text-ink-2"
                        style={{ gridTemplateColumns: GRID, gap: 24, background: 'var(--surface-2)', borderBottom: '1px solid var(--line)' }}
                    >
                        <span>{t('verbaende.columns.verband')}</span>
                        {SUB_ASSOCIATIONS_ENABLED && <span>{t('verbaende.columns.parent')}</span>}
                        <span>{t('verbaende.columns.organizations')}</span>
                        <span>{t('verbaende.columns.managers')}</span>
                        <span>{t('verbaende.columns.created')}</span>
                        <span className="sr-only">{t('verbaende.open.action')}</span>
                    </div>
                    {rows.map((row, i) => (
                        <div
                            key={row.slug}
                            className="trow"
                            style={{ gridTemplateColumns: GRID, gap: 24, borderBottom: i < rows.length - 1 ? '1px solid var(--line)' : 'none' }}
                            onClick={() => navigate(`/verbaende/${row.slug}`)}
                        >
                            <div className="min-w-0">
                                <div className="text-[14px] font-bold text-ink truncate">{row.name}</div>
                                <div className="text-[12px] text-ink-2 truncate">{row.slug}</div>
                            </div>
                            {SUB_ASSOCIATIONS_ENABLED && (
                                <span className="text-[13.5px] text-ink-2 truncate">
                                    {row.parentSlug ? (names.get(row.parentSlug) ?? row.parentSlug) : <span className="text-ink-3">—</span>}
                                </span>
                            )}
                            <span className="tnum text-[13.5px] text-ink-2">{formatNumber(row.organizationCount)}</span>
                            <span className="tnum text-[13.5px] text-ink-2">
                                {/* A sub-association without managers of its own is managed from above; only a top-level one has nobody. */}
                                {row.managerCount === 0 && row.parentSlug === null ? (
                                    <span className="badge badge--warn">{t('verbaende.noManager')}</span>
                                ) : (
                                    formatNumber(row.managerCount)
                                )}
                            </span>
                            <span className="tnum text-[13.5px] text-ink-2">{formatDate(row.createdAt) ?? ''}</span>
                            <button
                                type="button"
                                className="icbtn !w-9 !h-9 disabled:opacity-50 disabled:cursor-default"
                                disabled={openingSlug !== null}
                                aria-busy={openingSlug === row.slug}
                                aria-label={t('verbaende.open.actionFor', { name: row.name })}
                                title={t('verbaende.open.hint')}
                                onClick={(e) => {
                                    // The row itself leads to the detail page.
                                    e.stopPropagation();
                                    void openVerband(row.slug);
                                }}
                            >
                                {openingSlug === row.slug ? <span className="spinner" /> : <ExternalLink size={16} />}
                            </button>
                        </div>
                    ))}
                </div>
            )}

            {creating && rows && (
                <CreateVerbandDialog verbaende={rows} onClose={() => setCreating(false)} onCreated={(slug) => navigate(`/verbaende/${slug}`)} />
            )}
        </div>
    );
}
