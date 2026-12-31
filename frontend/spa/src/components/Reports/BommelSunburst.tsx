import { KeyboardEvent, PointerEvent, useEffect, useId, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import {
    ancestry,
    angles,
    arcPath,
    colorSlots,
    descendants,
    easeInOutCubic,
    interpolateView,
    labelArcPath,
    share,
    sunburstFill,
    viewOf,
    type SunburstNode,
    type SunburstView,
} from './sunburst';

/** Geometry in SVG units; the chart scales to its container through the viewBox. */
const SIZE = 560;
const RADIUS = SIZE / 2 - 6;
const CENTER_RADIUS = 76;
/** Rings shown around the bommel in the centre; deeper levels appear when zooming in. */
const RINGS = 3;
const RING_WIDTH = (RADIUS - CENTER_RADIUS) / RINGS;
const ZOOM_MS = 550;
/** Labels run along the arc; below this many characters a name is left to the tooltip and the list. */
const LABEL_FONT = 13.5;
const LABEL_CHAR_WIDTH = 7.4;
const LABEL_MIN_CHARS = 4;

interface BommelSunburstProps {
    root: SunburstNode;
    focus: SunburstNode;
    hoveredKey: string | null;
    onHover: (node: SunburstNode | null) => void;
    /** Click or Enter on a slice: the page decides between zooming in and opening the transactions. */
    onActivate: (node: SunburstNode) => void;
    /** Back to the parent of the bommel in the centre. */
    onZoomOut: () => void;
    format: (value: number) => string;
    percent: (fraction: number) => string;
}

interface Tip {
    node: SunburstNode;
    x: number;
    y: number;
    /** Width of the chart, to keep the tooltip inside it. */
    width: number;
}

/**
 * Interactive sunburst of the bommel tree: the bommel in focus sits in the centre, its sub-bommels form the rings
 * around it, each arc as wide as its share of the amount. Hovering highlights a bommel's path and shows its figures,
 * clicking zooms in with an animation, the centre leads back up.
 */
export function BommelSunburst({ root, focus, hoveredKey, onHover, onActivate, onZoomOut, format, percent }: BommelSunburstProps) {
    const { t } = useTranslation();
    const containerRef = useRef<HTMLDivElement>(null);
    const labelId = `sunburst-label-${useId().replace(/[^a-zA-Z0-9_-]/g, '')}`;
    const [tip, setTip] = useState<Tip | null>(null);

    // The view is animated from the previous focus to the new one; the ref keeps where an interrupted animation stood.
    const [view, setView] = useState<SunburstView>(() => viewOf(focus));
    const viewRef = useRef(view);
    const target = useMemo(() => viewOf(focus), [focus]);
    useEffect(() => {
        const from = viewRef.current;
        if (from.x0 === target.x0 && from.x1 === target.x1 && from.depth === target.depth) {
            return;
        }
        // With reduced motion the first frame already lands on the target.
        const duration = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 0 : ZOOM_MS;
        let frame = 0;
        const start = performance.now();
        const step = (now: number) => {
            const progress = duration > 0 ? Math.min(1, (now - start) / duration) : 1;
            viewRef.current = interpolateView(from, target, easeInOutCubic(progress));
            setView(viewRef.current);
            if (progress < 1) {
                frame = requestAnimationFrame(step);
            }
        };
        frame = requestAnimationFrame(step);
        return () => cancelAnimationFrame(frame);
    }, [target]);

    const highlighted = useMemo(() => {
        const node = hoveredKey ? descendants(root).find((n) => n.key === hoveredKey) : undefined;
        return node ? new Set(ancestry(node).map((n) => n.key)) : null;
    }, [root, hoveredKey]);
    const slots = useMemo(() => colorSlots(focus), [focus]);
    const slotOf = (node: SunburstNode) => slots.get(node.key) ?? -1;

    const arcs = useMemo(
        () =>
            descendants(root)
                .filter((n) => n !== root)
                .map((node) => {
                    const ring = node.depth - view.depth;
                    const r0 = Math.max(CENTER_RADIUS, CENTER_RADIUS + (ring - 1) * RING_WIDTH);
                    const r1 = Math.min(RADIUS, CENTER_RADIUS + ring * RING_WIDTH);
                    const { a0, a1 } = angles(node, view);
                    return { node, ring, r0, r1, a0, a1 };
                })
                .filter(({ r0, r1, a0, a1 }) => r1 - r0 > 0.5 && a1 - a0 > 0.0005),
        [root, view]
    );

    const showTip = (node: SunburstNode, e: PointerEvent) => {
        const box = containerRef.current?.getBoundingClientRect();
        if (box) {
            setTip({ node, x: e.clientX - box.left, y: e.clientY - box.top, width: box.width });
        }
        onHover(node);
    };
    const hideTip = () => {
        setTip(null);
        onHover(null);
    };
    const onKey = (node: SunburstNode) => (e: KeyboardEvent) => {
        if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            onActivate(node);
        }
    };

    const nodeName = (node: SunburstNode) => (node.direct ? t('reports.bommelView.directOn', { name: node.name }) : node.name);
    const zoomable = (node: SunburstNode) => !node.direct && node.children.length > 0;

    return (
        <div ref={containerRef} className="relative mx-auto w-full max-w-[640px]">
            <svg
                viewBox={`${-SIZE / 2} ${-SIZE / 2} ${SIZE} ${SIZE}`}
                className="block h-auto w-full select-none"
                role="group"
                aria-label={t('reports.bommelView.chartLabel', { name: focus.name })}
                onKeyDown={(e) => {
                    if ((e.key === 'Escape' || e.key === 'Backspace') && focus.parent) {
                        e.preventDefault();
                        onZoomOut();
                    }
                }}
                onPointerLeave={hideTip}
            >
                {arcs.map(({ node, ring, r0, r1, a0, a1 }) => {
                    const dimmed = highlighted != null && !highlighted.has(node.key);
                    return (
                        <path
                            key={node.key}
                            d={arcPath(a0, a1, r0, r1)}
                            fill={sunburstFill(slotOf(node), node.direct, ring)}
                            fillRule="evenodd"
                            stroke="var(--background-secondary)"
                            strokeWidth={2}
                            strokeLinejoin="round"
                            opacity={dimmed ? 0.35 : 1}
                            className="cursor-pointer outline-none transition-opacity duration-150 focus-visible:[stroke:var(--foreground)]"
                            tabIndex={ring >= 1 && ring <= RINGS ? 0 : -1}
                            role="button"
                            aria-label={`${nodeName(node)}: ${format(node.value)}, ${percent(share(node.value, focus.value))}`}
                            onPointerMove={(e) => showTip(node, e)}
                            onClick={() => {
                                setTip(null);
                                onActivate(node);
                            }}
                            onKeyDown={onKey(node)}
                            onFocus={() => onHover(node)}
                            onBlur={() => onHover(null)}
                        />
                    );
                })}

                {/* Labels along the middle of each arc, where at least a few letters fit; text ink with a halo, never the series colour. */}
                <g pointerEvents="none" aria-hidden="true">
                    {arcs.map(({ node, r0, r1, a0, a1 }) => {
                        const rMid = (r0 + r1) / 2;
                        if (r1 - r0 < LABEL_FONT + 8) {
                            return null;
                        }
                        const maxChars = Math.floor(((a1 - a0) * rMid - 14) / LABEL_CHAR_WIDTH);
                        if (maxChars < LABEL_MIN_CHARS) {
                            return null;
                        }
                        const full = node.direct ? t('reports.bommelView.direct') : node.name;
                        const text = full.length > maxChars ? `${full.slice(0, maxChars - 1).trimEnd()}…` : full;
                        const id = `${labelId}-${node.key}`;
                        const dimmed = highlighted != null && !highlighted.has(node.key);
                        return (
                            <g key={node.key} opacity={dimmed ? 0.4 : 1}>
                                <path id={id} d={labelArcPath(a0, a1, rMid)} fill="none" />
                                <text
                                    dy="0.35em"
                                    fontSize={LABEL_FONT}
                                    fontWeight={node.direct ? 600 : 700}
                                    fontStyle={node.direct ? 'italic' : undefined}
                                    fill="var(--foreground)"
                                    stroke="var(--background-secondary)"
                                    strokeWidth={3.5}
                                    strokeLinejoin="round"
                                    paintOrder="stroke"
                                >
                                    <textPath href={`#${id}`} startOffset="50%" textAnchor="middle">
                                        {text}
                                    </textPath>
                                </text>
                            </g>
                        );
                    })}
                </g>

                {/* Centre: the bommel in focus with its total; clicking it goes one level up. */}
                <g
                    role={focus.parent ? 'button' : undefined}
                    tabIndex={focus.parent ? 0 : undefined}
                    aria-label={focus.parent ? t('reports.bommelView.zoomOut', { name: focus.parent.name }) : undefined}
                    className={focus.parent ? 'cursor-pointer outline-none [&:focus-visible>circle]:[stroke:var(--foreground)]' : undefined}
                    onClick={focus.parent ? onZoomOut : undefined}
                    onKeyDown={(e) => {
                        if (focus.parent && (e.key === 'Enter' || e.key === ' ')) {
                            e.preventDefault();
                            onZoomOut();
                        }
                    }}
                    onPointerEnter={hideTip}
                >
                    <circle r={CENTER_RADIUS - 3} fill="var(--background-secondary)" stroke="var(--border-soft)" strokeWidth={1.5} />
                    <foreignObject x={-CENTER_RADIUS + 10} y={-CENTER_RADIUS + 10} width={(CENTER_RADIUS - 10) * 2} height={(CENTER_RADIUS - 10) * 2}>
                        <div className="flex h-full flex-col items-center justify-center text-center leading-tight">
                            {focus.emoji && <span className="text-[20px]">{focus.emoji}</span>}
                            <span className="line-clamp-2 max-w-full break-words text-[14px] font-bold text-foreground">{focus.name}</span>
                            <span className="mt-0.5 text-[16px] font-extrabold tabular-nums text-foreground">{format(focus.value)}</span>
                            {focus.parent && <span className="mt-1 text-[12px] font-semibold text-muted-foreground">↑ {t('reports.bommelView.back')}</span>}
                        </div>
                    </foreignObject>
                </g>
            </svg>

            {tip && (
                <SunburstTooltip
                    tip={tip}
                    fill={sunburstFill(slotOf(tip.node), tip.node.direct)}
                    focus={focus}
                    root={root}
                    name={nodeName(tip.node)}
                    zoomable={zoomable(tip.node)}
                    format={format}
                    percent={percent}
                />
            )}
        </div>
    );
}

/** Figures of the hovered slice, next to the pointer; flips to the left near the right edge. */
function SunburstTooltip({
    tip,
    fill,
    focus,
    root,
    name,
    zoomable,
    format,
    percent,
}: {
    tip: Tip;
    fill: string;
    focus: SunburstNode;
    root: SunburstNode;
    name: string;
    zoomable: boolean;
    format: (value: number) => string;
    percent: (fraction: number) => string;
}) {
    const { t } = useTranslation();
    const { node } = tip;
    const path = ancestry(node)
        .slice(0, -1)
        .map((n) => n.name)
        .join(' › ');
    const flip = tip.x > tip.width - 266;
    return (
        <div
            role="tooltip"
            className="pointer-events-none absolute z-10 w-[250px] rounded-xl border border-[var(--border-soft)] bg-[var(--background-secondary)] px-3.5 py-3 text-[14px] shadow-[var(--shadow-lg)]"
            style={{ left: flip ? tip.x - 264 : tip.x + 14, top: Math.max(0, tip.y - 20) }}
        >
            {path && <div className="truncate text-[12.5px] text-muted-foreground">{path}</div>}
            <div className="flex items-center gap-2 font-bold text-foreground">
                <span className="h-2.5 w-2.5 shrink-0 rounded-[3px]" style={{ background: fill }} aria-hidden="true" />
                <span className="truncate">
                    {node.emoji && !node.direct ? `${node.emoji} ` : ''}
                    {name}
                </span>
            </div>
            <div className="mt-1 text-[16px] font-extrabold tabular-nums text-foreground">{format(node.value)}</div>
            <div className="mt-1 flex flex-col gap-0.5 text-[13px] text-muted-foreground">
                {node.parent && node.parent !== focus && (
                    <span>{t('reports.bommelView.shareOf', { percent: percent(share(node.value, node.parent.value)), name: node.parent.name })}</span>
                )}
                <span>{t('reports.bommelView.shareOf', { percent: percent(share(node.value, focus.value)), name: focus.name })}</span>
                {focus !== root && <span>{t('reports.bommelView.shareOfTotal', { percent: percent(share(node.value, root.value)) })}</span>}
            </div>
            <div className="mt-2 border-t border-[var(--border-soft)] pt-1.5 text-[12.5px] font-semibold text-[var(--purple-600)]">
                {zoomable ? t('reports.bommelView.clickToZoom') : t('reports.bommelView.clickForTransactions')}
            </div>
        </div>
    );
}

export default BommelSunburst;
