/**
 * Layout of the bommel sunburst: builds the bommel tree with the amounts booked on each bommel, sums them up the tree,
 * and places every bommel on the circle. Pure functions, no React, so the geometry is testable on its own.
 */

/** The fields of a bommel the sunburst needs. */
export interface SunburstBommel {
    id?: number;
    name?: string;
    emoji?: string;
    parent?: { id?: number };
}

export interface SunburstNode {
    /** Bommel id as text, or `direct-<id>` for the slice booked directly on a bommel that has sub-bommels. */
    key: string;
    bommelId: number;
    name: string;
    emoji?: string;
    /** The slice for the amount booked directly on a bommel that also has sub-bommels. */
    direct: boolean;
    /** Amount booked on this bommel itself. */
    own: number;
    /** Amount of this bommel and everything below it. */
    value: number;
    depth: number;
    /** Start and end on the full circle, as fractions of the root (0..1). */
    x0: number;
    x1: number;
    /**
     * Position among all sub-bommels of its parent by id, also those without an amount; -1 for the root and a direct
     * slice. Gives the colour, so it follows the bommel and not its rank: a period change does not repaint it.
     */
    order: number;
    parent: SunburstNode | null;
    children: SunburstNode[];
}

/** How many categorical colours the palette has; further top-level branches are drawn neutral, never with a repeated hue. */
export const SERIES_COUNT = 8;

/**
 * Builds the sunburst tree. Bommels without an amount in their whole subtree are left out. Children are ordered by
 * amount, largest first, the directly booked slice last.
 */
export function buildSunburst(bommels: SunburstBommel[], amounts: ReadonlyMap<number, number>): SunburstNode | null {
    const withId = bommels.filter((b): b is SunburstBommel & { id: number } => b.id != null);
    const ids = new Set(withId.map((b) => b.id));
    const childrenOf = new Map<number, (SunburstBommel & { id: number })[]>();
    let root: (SunburstBommel & { id: number }) | undefined;
    for (const b of withId) {
        const parentId = b.parent?.id;
        if (parentId == null || !ids.has(parentId)) {
            root ??= b;
            continue;
        }
        const list = childrenOf.get(parentId) ?? [];
        list.push(b);
        childrenOf.set(parentId, list);
    }
    if (!root) {
        return null;
    }

    const orderOf = new Map<number, number>();
    for (const siblings of childrenOf.values()) {
        [...siblings].sort((a, b) => a.id - b.id).forEach((b, i) => orderOf.set(b.id, i));
    }

    const build = (b: SunburstBommel & { id: number }, depth: number, parent: SunburstNode | null): SunburstNode => {
        const own = Math.max(0, amounts.get(b.id) ?? 0);
        const node: SunburstNode = {
            key: String(b.id),
            bommelId: b.id,
            name: b.name ?? '',
            emoji: b.emoji,
            direct: false,
            own,
            value: own,
            depth,
            x0: 0,
            x1: 0,
            order: orderOf.get(b.id) ?? -1,
            parent,
            children: [],
        };
        const children = (childrenOf.get(b.id) ?? [])
            .map((c) => build(c, depth + 1, node))
            .filter((c) => c.value > 0)
            .sort((a, c) => c.value - a.value || a.name.localeCompare(c.name));
        node.value = own + children.reduce((sum, c) => sum + c.value, 0);
        if (children.length > 0 && own > 0) {
            children.push({
                ...node,
                key: `direct-${b.id}`,
                direct: true,
                order: -1,
                value: own,
                depth: depth + 1,
                parent: node,
                children: [],
            });
        }
        node.children = children;
        return node;
    };

    const tree = build(root, 0, null);
    place(tree, 0, 1);
    return tree;
}

/** Splits the parent's span among its children in proportion to their amounts. */
function place(node: SunburstNode, x0: number, x1: number) {
    node.x0 = x0;
    node.x1 = x1;
    let start = x0;
    for (const child of node.children) {
        const end = node.value > 0 ? start + ((x1 - x0) * child.value) / node.value : start;
        place(child, start, end);
        start = end;
    }
}

/** Every node of the tree, parents before their children. */
export function descendants(node: SunburstNode): SunburstNode[] {
    return [node, ...node.children.flatMap(descendants)];
}

/** The path from the root down to the node, root first. */
export function ancestry(node: SunburstNode): SunburstNode[] {
    const path: SunburstNode[] = [];
    for (let n: SunburstNode | null = node; n; n = n.parent) {
        path.unshift(n);
    }
    return path;
}

/** Ids of the bommel and all bommels below it, the bommel first: the shape the transactions filter takes. */
export function subtreeBommelIds(node: SunburstNode): number[] {
    if (node.direct) {
        return [node.bommelId];
    }
    return descendants(node)
        .filter((n) => !n.direct)
        .map((n) => n.bommelId);
}

export function findNode(root: SunburstNode, key: string): SunburstNode | undefined {
    return descendants(root).find((n) => n.key === key);
}

/** The part of the tree the chart shows: the span of the bommel in the centre and its depth. Animated between foci. */
export interface SunburstView {
    x0: number;
    x1: number;
    depth: number;
}

export function viewOf(node: SunburstNode): SunburstView {
    return { x0: node.x0, x1: node.x1, depth: node.depth };
}

export function interpolateView(from: SunburstView, to: SunburstView, t: number): SunburstView {
    return {
        x0: from.x0 + (to.x0 - from.x0) * t,
        x1: from.x1 + (to.x1 - from.x1) * t,
        depth: from.depth + (to.depth - from.depth) * t,
    };
}

export const easeInOutCubic = (t: number) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);

const TAU = Math.PI * 2;

/** Angles of a node in the given view, in radians clockwise from 12 o'clock; outside the view it collapses to an edge. */
export function angles(node: SunburstNode, view: SunburstView): { a0: number; a1: number } {
    const span = view.x1 - view.x0 || 1;
    const clamp = (x: number) => Math.max(0, Math.min(1, (x - view.x0) / span));
    return { a0: clamp(node.x0) * TAU, a1: clamp(node.x1) * TAU };
}

/** Rounded to 3 decimals, without a "-0.000" for values that are zero but for floating-point noise. */
const fixed = (v: number) => {
    const rounded = Math.round(v * 1000) / 1000;
    return (rounded === 0 ? 0 : rounded).toFixed(3);
};
const point = (a: number, r: number) => `${fixed(r * Math.sin(a))},${fixed(-r * Math.cos(a))}`;

/** SVG path of a ring segment between two angles and two radii, centred on the origin. A full turn becomes a ring. */
export function arcPath(a0: number, a1: number, r0: number, r1: number): string {
    const sweep = a1 - a0;
    if (sweep >= TAU - 1e-6) {
        // A single arc cannot close on itself: draw the outer and inner circle as two halves each, the inner one
        // counter-clockwise so the even-odd rule leaves the hole.
        const outer = `M0,${-r1}A${r1},${r1} 0 1 1 0,${r1}A${r1},${r1} 0 1 1 0,${-r1}Z`;
        return r0 > 0 ? `${outer}M0,${-r0}A${r0},${r0} 0 1 0 0,${r0}A${r0},${r0} 0 1 0 0,${-r0}Z` : outer;
    }
    const large = sweep > Math.PI ? 1 : 0;
    const outer = `M${point(a0, r1)}A${r1},${r1} 0 ${large} 1 ${point(a1, r1)}`;
    if (r0 <= 0) {
        return `${outer}L0,0Z`;
    }
    return `${outer}L${point(a1, r0)}A${r0},${r0} 0 ${large} 0 ${point(a0, r0)}Z`;
}

/**
 * Colour slot of every node below the bommel in focus: each sub-bommel of the focus is one branch with its own hue,
 * by its position among its siblings, and everything below it shares that hue. Branches past the palette and the
 * slice booked directly on the focus stay neutral (-1) rather than repeating a hue. Nodes outside the focus have none.
 */
export function colorSlots(focus: SunburstNode): Map<string, number> {
    const slots = new Map<string, number>();
    for (const branch of focus.children) {
        const slot = branch.order >= 0 && branch.order < SERIES_COUNT ? branch.order : -1;
        for (const node of descendants(branch)) {
            slots.set(node.key, slot);
        }
    }
    return slots;
}

/**
 * Fill of a node: its branch's hue, paler with every ring further out, and paler again for the slice booked directly
 * on a bommel, so it reads as "the rest of the parent" rather than as another sub-bommel.
 */
export function sunburstFill(slot: number, direct: boolean, ring = 1): string {
    const base = slot >= 0 ? `var(--series-${slot + 1})` : 'var(--series-neutral)';
    const strength = Math.max(45, Math.min(100, 100 - (ring - 1) * 27)) * (direct ? 0.5 : 1);
    return strength >= 100 ? base : `color-mix(in oklab, ${base} ${strength.toFixed(0)}%, var(--background-secondary))`;
}

/**
 * Path for a label that runs along the arc, centred on the arc's middle at radius r. On the lower half it runs the other
 * way round, so the text reads left to right and never stands on its head.
 */
export function labelArcPath(a0: number, a1: number, r: number): string {
    const mid = (a0 + a1) / 2;
    const span = Math.min(a1 - a0, TAU - 0.01);
    const start = mid - span / 2;
    const end = mid + span / 2;
    const large = span > Math.PI ? 1 : 0;
    const lower = mid > Math.PI / 2 && mid < (3 * Math.PI) / 2;
    return lower ? `M${point(end, r)}A${r},${r} 0 ${large} 0 ${point(start, r)}` : `M${point(start, r)}A${r},${r} 0 ${large} 1 ${point(end, r)}`;
}

/** Share of a part in a whole, as a fraction; 0 when the whole is empty. */
export function share(part: number, whole: number): number {
    return whole > 0 ? part / whole : 0;
}
