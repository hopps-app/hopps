import { AlertTriangle, ChevronRight, List, PieChart } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';

import { BommelSunburst } from './BommelSunburst';
import { ancestry, buildSunburst, colorSlots, findNode, share, subtreeBommelIds, sunburstFill, type SunburstNode } from './sunburst';

import { TableEmptyState } from '@/components/common';
import { Skeleton } from '@/components/Dashboard/SectionState';
import { SegmentedControl } from '@/components/ui/SegmentedControl';
import { PeriodField, ToggleField } from '@/components/views/Bommel/components';
import { currentYearPeriod, periodToRange, type Period } from '@/components/views/Bommel/period';
import { useBommelStatistics } from '@/hooks/queries/useBommelStatistics';
import { useCurrency } from '@/hooks/use-currency';
import { useEnsureBommels } from '@/hooks/use-ensure-bommels';
import { cn } from '@/lib/utils';
import { useBommelsStore } from '@/store/bommels/bommelsStore';

type Metric = 'expenses' | 'income';

const CARD = 'rounded-[var(--r-card)] border border-[var(--border-soft)] bg-[var(--background-secondary)]';

/**
 * Reports tab "By bommel": where the money goes across the bommel structure, as a sunburst to explore by hovering
 * and zooming, with a breakdown list of the bommel in focus next to it (also the accessible table view of the chart).
 */
export function BommelExpensesReport() {
    const { t, i18n } = useTranslation();
    const { format } = useCurrency();
    const navigate = useNavigate();
    useEnsureBommels();

    const [period, setPeriod] = useState<Period>(() => currentYearPeriod());
    const [metric, setMetric] = useState<Metric>('expenses');
    // Drafts count by default, as in the category group report on the same page, so both tabs show the same totals.
    const [includeDrafts, setIncludeDrafts] = useState(true);
    const [focusKey, setFocusKey] = useState<string | null>(null);
    const [hoveredKey, setHoveredKey] = useState<string | null>(null);

    const { startDate, endDate } = periodToRange(period);
    const { data, isLoading, isError } = useBommelStatistics(startDate, endDate, includeDrafts);
    const allBommels = useBommelsStore((s) => s.allBommels);
    const bommelsLoading = useBommelsStore((s) => s.isLoading);

    const root = useMemo(() => {
        const amounts = new Map<number, number>();
        for (const [id, stats] of Object.entries(data?.statistics ?? {})) {
            amounts.set(Number(id), Number((metric === 'expenses' ? stats.expenses : stats.income) ?? 0));
        }
        return buildSunburst(allBommels, amounts);
    }, [allBommels, data, metric]);

    // The focus is kept by key, so it survives a new period or metric; when that bommel has nothing left, back to the top.
    const focusCandidate = root && focusKey ? findNode(root, focusKey) : undefined;
    const focus = focusCandidate && !focusCandidate.direct && focusCandidate.children.length > 0 ? focusCandidate : root;

    const percentFormat = useMemo(() => new Intl.NumberFormat(i18n.language, { style: 'percent', maximumFractionDigits: 1 }), [i18n.language]);
    const percent = (fraction: number) => percentFormat.format(fraction);

    const showTransactions = (node: SunburstNode) => navigate(`/transactions?bommelId=${subtreeBommelIds(node).join(',')}`);
    const activate = (node: SunburstNode) => {
        if (!node.direct && node.children.length > 0) {
            setFocusKey(node.key);
            setHoveredKey(null);
        } else {
            showTransactions(node);
        }
    };
    const zoomTo = (node: SunburstNode) => {
        setFocusKey(node.parent ? node.key : null);
        setHoveredKey(null);
    };

    const loading = isLoading || (bommelsLoading && allBommels.length === 0);

    return (
        <div className="flex min-h-0 flex-1 flex-col gap-4">
            <div className={cn(CARD, 'flex flex-wrap items-center gap-x-6 gap-y-3 px-[22px] py-4')}>
                <PeriodField period={period} onChange={setPeriod} info={t('reports.bommelView.periodInfo')} />
                <SegmentedControl
                    ariaLabel={t('reports.bommelView.metric')}
                    value={metric}
                    onChange={setMetric}
                    options={[
                        { value: 'expenses', label: t('reports.table.expense') },
                        { value: 'income', label: t('reports.table.income') },
                    ]}
                />
                <ToggleField
                    label={t('bommel.includeDrafts')}
                    info={t('bommel.includeDraftsInfo')}
                    checked={includeDrafts}
                    onCheckedChange={setIncludeDrafts}
                />
            </div>

            {loading ? (
                <SunburstSkeleton />
            ) : isError ? (
                <div className={CARD}>
                    <TableEmptyState icon={AlertTriangle} title={t('reports.error.title')} text={t('reports.error.description')} />
                </div>
            ) : !root || !focus || root.value <= 0 ? (
                <div className={CARD}>
                    <TableEmptyState
                        icon={PieChart}
                        title={t(metric === 'expenses' ? 'reports.bommelView.empty.expensesTitle' : 'reports.bommelView.empty.incomeTitle')}
                        text={t('reports.bommelView.empty.description')}
                    />
                </div>
            ) : (
                <div className={cn(CARD, 'grid gap-6 p-5 lg:grid-cols-[minmax(0,1fr)_minmax(300px,360px)]')}>
                    <div className="flex min-w-0 flex-col gap-3">
                        <Breadcrumb focus={focus} onSelect={zoomTo} />
                        <BommelSunburst
                            root={root}
                            focus={focus}
                            hoveredKey={hoveredKey}
                            onHover={(node) => setHoveredKey(node?.key ?? null)}
                            onActivate={activate}
                            onZoomOut={() => focus.parent && zoomTo(focus.parent)}
                            format={format}
                            percent={percent}
                        />
                        <p className="text-center text-[13.5px] text-muted-foreground">{t('reports.bommelView.hint')}</p>
                    </div>
                    <Breakdown
                        root={root}
                        focus={focus}
                        metric={metric}
                        hoveredKey={hoveredKey}
                        onHover={setHoveredKey}
                        onActivate={activate}
                        onShowTransactions={showTransactions}
                        format={format}
                        percent={percent}
                    />
                </div>
            )}
        </div>
    );
}

/** Path from the organization down to the bommel in the centre; every step leads back to that level. */
function Breadcrumb({ focus, onSelect }: { focus: SunburstNode; onSelect: (node: SunburstNode) => void }) {
    const { t } = useTranslation();
    const path: SunburstNode[] = [];
    for (let n: SunburstNode | null = focus; n; n = n.parent) {
        path.unshift(n);
    }
    return (
        <nav aria-label={t('reports.bommelView.breadcrumb')} className="flex min-h-8 flex-wrap items-center gap-0.5 text-[14.5px]">
            {path.map((node, i) => {
                const last = i === path.length - 1;
                return (
                    <span key={node.key} className="flex items-center gap-0.5">
                        {i > 0 && <ChevronRight size={14} className="text-[var(--ink-faint)]" aria-hidden="true" />}
                        {last ? (
                            <span aria-current="page" className="px-1.5 py-1 font-bold text-foreground">
                                {node.emoji ? `${node.emoji} ` : ''}
                                {node.name}
                            </span>
                        ) : (
                            <button
                                type="button"
                                onClick={() => onSelect(node)}
                                className="rounded-md px-1.5 py-1 font-semibold text-muted-foreground transition-colors hover:bg-[var(--surface-track)] hover:text-foreground"
                            >
                                {node.emoji ? `${node.emoji} ` : ''}
                                {node.name}
                            </button>
                        )}
                    </span>
                );
            })}
        </nav>
    );
}

/** The bommels directly under the one in focus with amount and share; hovering a row highlights its arc. */
function Breakdown({
    root,
    focus,
    metric,
    hoveredKey,
    onHover,
    onActivate,
    onShowTransactions,
    format,
    percent,
}: {
    root: SunburstNode;
    focus: SunburstNode;
    metric: Metric;
    hoveredKey: string | null;
    onHover: (key: string | null) => void;
    onActivate: (node: SunburstNode) => void;
    onShowTransactions: (node: SunburstNode) => void;
    format: (value: number) => string;
    percent: (fraction: number) => string;
}) {
    const { t } = useTranslation();
    const max = Math.max(...focus.children.map((c) => c.value), 1);
    const slots = colorSlots(focus);
    // A row lights up while its bommel or anything below it is hovered in the chart.
    const hovered = hoveredKey ? findNode(root, hoveredKey) : undefined;
    const lit = new Set(hovered ? ancestry(hovered).map((n) => n.key) : []);
    return (
        <div className="flex min-w-0 flex-col">
            <div className="border-b border-[var(--border-soft)] pb-3">
                <div className="text-xs font-extrabold uppercase tracking-[0.04em] text-[var(--ink-faint)]">
                    {t(metric === 'expenses' ? 'reports.bommelView.expensesOf' : 'reports.bommelView.incomeOf', { name: focus.name })}
                </div>
                <div className="mt-1 text-[24px] font-extrabold tabular-nums text-foreground">{format(focus.value)}</div>
                {focus !== root && (
                    <div className="text-[14px] text-muted-foreground">
                        {t('reports.bommelView.shareOfTotal', { percent: percent(share(focus.value, root.value)) })}
                    </div>
                )}
            </div>

            {focus.children.length === 0 ? (
                <p className="py-4 text-[14px] text-muted-foreground">{t('reports.bommelView.noSubBommels')}</p>
            ) : (
                <ul className="flex flex-col py-1" onPointerLeave={() => onHover(null)}>
                    {focus.children.map((node) => {
                        const zoomable = !node.direct && node.children.length > 0;
                        const name = node.direct ? t('reports.bommelView.directOn', { name: node.name }) : node.name;
                        return (
                            <li
                                key={node.key}
                                className={cn('group flex items-center gap-1 rounded-lg transition-colors', lit.has(node.key) && 'bg-[var(--surface-track)]')}
                                onPointerEnter={() => onHover(node.key)}
                            >
                                <button
                                    type="button"
                                    onClick={() => onActivate(node)}
                                    onFocus={() => onHover(node.key)}
                                    onBlur={() => onHover(null)}
                                    title={zoomable ? t('reports.bommelView.clickToZoom') : t('reports.bommelView.clickForTransactions')}
                                    className="flex min-w-0 flex-1 flex-col gap-1.5 rounded-lg px-2 py-2.5 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--purple-300)]"
                                >
                                    <span className="flex w-full items-center gap-2">
                                        <span
                                            className="h-3 w-3 shrink-0 rounded-[4px]"
                                            style={{ background: sunburstFill(slots.get(node.key) ?? -1, node.direct) }}
                                            aria-hidden="true"
                                        />
                                        <span className={cn('min-w-0 flex-1 truncate text-[14.5px] text-foreground', node.direct ? 'italic' : 'font-bold')}>
                                            {!node.direct && node.emoji ? `${node.emoji} ` : ''}
                                            {name}
                                        </span>
                                        <span className="shrink-0 text-[14.5px] font-bold tabular-nums text-foreground">{format(node.value)}</span>
                                    </span>
                                    <span className="flex w-full items-center gap-2 pl-5">
                                        <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-[var(--surface-track)]">
                                            <span
                                                className="block h-full rounded-full"
                                                style={{
                                                    width: `${Math.max(2, (node.value / max) * 100)}%`,
                                                    background: sunburstFill(slots.get(node.key) ?? -1, node.direct),
                                                }}
                                            />
                                        </span>
                                        <span className="w-14 shrink-0 text-right text-[14px] tabular-nums text-muted-foreground">
                                            {percent(share(node.value, focus.value))}
                                        </span>
                                    </span>
                                </button>
                                {zoomable && (
                                    <button
                                        type="button"
                                        onClick={() => onShowTransactions(node)}
                                        aria-label={t('reports.bommelView.transactionsOf', { name: node.name })}
                                        title={t('reports.bommelView.transactionsOf', { name: node.name })}
                                        className="grid h-8 w-8 shrink-0 place-items-center rounded-md text-muted-foreground opacity-60 transition hover:bg-[var(--background-secondary)] hover:text-foreground hover:opacity-100 focus-visible:opacity-100 group-hover:opacity-100"
                                    >
                                        <List size={16} aria-hidden="true" />
                                    </button>
                                )}
                            </li>
                        );
                    })}
                </ul>
            )}

            <button
                type="button"
                onClick={() => onShowTransactions(focus)}
                className="mt-auto flex items-center justify-center gap-1.5 rounded-lg border border-[var(--border-soft)] px-3 py-2 text-[14px] font-bold text-foreground transition-colors hover:bg-[var(--surface-track)]"
            >
                <List size={15} aria-hidden="true" />
                {t('reports.bommelView.transactionsOf', { name: focus.name })}
            </button>
        </div>
    );
}

function SunburstSkeleton() {
    const { t } = useTranslation();
    return (
        <div role="status" aria-busy="true" aria-live="polite" className={cn(CARD, 'grid gap-6 p-5 lg:grid-cols-[minmax(0,1fr)_minmax(300px,360px)]')}>
            <span className="sr-only">{t('common.loading')}</span>
            <div className="flex flex-col items-center gap-3">
                <Skeleton className="h-5 w-40 self-start" />
                <Skeleton className="aspect-square w-full max-w-[460px] rounded-full" />
            </div>
            <div className="flex flex-col gap-3">
                <Skeleton className="h-3 w-28" />
                <Skeleton className="h-7 w-36" />
                {Array.from({ length: 5 }).map((_, i) => (
                    <Skeleton key={i} className="h-10 w-full" />
                ))}
            </div>
        </div>
    );
}

export default BommelExpensesReport;
