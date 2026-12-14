import { describe, expect, it } from 'vitest';

import { ancestry, angles, arcPath, buildSunburst, colorSlots, findNode, interpolateView, SERIES_COUNT, subtreeBommelIds, viewOf } from '../sunburst';

// Verein ─┬─ Jugend ─┬─ Fußball
//         │          └─ Handball
//         ├─ Vorstand
//         └─ Fest (no amount)
const bommels = [
    { id: 1, name: 'Verein' },
    { id: 2, name: 'Jugend', parent: { id: 1 } },
    { id: 3, name: 'Vorstand', parent: { id: 1 } },
    { id: 4, name: 'Fußball', emoji: '⚽', parent: { id: 2 } },
    { id: 5, name: 'Handball', parent: { id: 2 } },
    { id: 6, name: 'Fest', parent: { id: 1 } },
];

const amounts = new Map([
    [1, 100],
    [2, 50],
    [3, 150],
    [4, 120],
    [5, 80],
]);

describe('buildSunburst', () => {
    const root = buildSunburst(bommels, amounts)!;

    it('sums every bommel with all bommels below it', () => {
        expect(root.value).toBe(500);
        expect(findNode(root, '2')!.value).toBe(250);
        expect(findNode(root, '3')!.value).toBe(150);
    });

    it('leaves out bommels without any amount', () => {
        expect(findNode(root, '6')).toBeUndefined();
    });

    it('orders children by amount and adds the directly booked amount as the last slice', () => {
        expect(root.children.map((c) => c.key)).toEqual(['2', '3', 'direct-1']);
        const direct = root.children[2];
        expect(direct).toMatchObject({ direct: true, value: 100, depth: 1, bommelId: 1, children: [] });
        expect(findNode(root, '2')!.children.map((c) => c.key)).toEqual(['4', '5', 'direct-2']);
    });

    it('does not add a direct slice to a bommel without sub-bommels', () => {
        expect(findNode(root, '3')!.children).toEqual([]);
    });

    it('splits the circle in proportion to the amounts', () => {
        const jugend = findNode(root, '2')!;
        expect(jugend.x0).toBe(0);
        expect(jugend.x1).toBeCloseTo(0.5);
        expect(findNode(root, '3')!.x0).toBeCloseTo(0.5);
        expect(findNode(root, '3')!.x1).toBeCloseTo(0.8);
        expect(findNode(root, '4')!.x1).toBeCloseTo(0.24);
        expect(root.children[2].x1).toBeCloseTo(1);
    });

    it('ignores negative amounts and returns null without bommels', () => {
        expect(buildSunburst(bommels, new Map([[3, -5]]))!.value).toBe(0);
        expect(buildSunburst([], amounts)).toBeNull();
    });
});

describe('colorSlots', () => {
    const root = buildSunburst(bommels, amounts)!;

    it('gives each branch under the focus a hue by its position among its siblings, not by rank, and passes it down', () => {
        const slots = colorSlots(root);
        // Jugend (id 2) keeps the first hue even when Vorstand (id 3) has the larger amount
        const swapped = colorSlots(
            buildSunburst(
                bommels,
                new Map([
                    [3, 999],
                    [4, 1],
                ])
            )!
        );
        expect(slots.get('2')).toBe(0);
        expect(swapped.get('2')).toBe(0);
        expect(slots.get('3')).toBe(1);
        expect(swapped.get('3')).toBe(1);
        expect(slots.get('4')).toBe(0);
        expect(slots.get('direct-2')).toBe(0);
        expect(slots.get('direct-1')).toBe(-1);
        expect(slots.has('1')).toBe(false);
    });

    it('starts over below a zoomed-in bommel', () => {
        const slots = colorSlots(findNode(root, '2')!);
        expect(slots.get('4')).toBe(0);
        expect(slots.get('5')).toBe(1);
        expect(slots.get('direct-2')).toBe(-1);
        expect(slots.has('3')).toBe(false);
    });

    it('keeps the hue of a bommel when a sibling has nothing in the period, and goes neutral past the palette', () => {
        const many = [{ id: 1, name: 'Root' }, ...Array.from({ length: SERIES_COUNT + 2 }, (_, i) => ({ id: i + 10, name: `B${i}`, parent: { id: 1 } }))];
        const slots = colorSlots(buildSunburst(many, new Map(many.filter((b) => b.id !== 10).map((b) => [b.id, 1])))!);
        expect(slots.has('10')).toBe(false);
        expect(slots.get('11')).toBe(1);
        expect(slots.get(String(10 + SERIES_COUNT - 1))).toBe(SERIES_COUNT - 1);
        expect(slots.get(String(10 + SERIES_COUNT))).toBe(-1);
    });
});

describe('navigation helpers', () => {
    const root = buildSunburst(bommels, amounts)!;

    it('lists the path from the root', () => {
        expect(ancestry(findNode(root, '4')!).map((n) => n.name)).toEqual(['Verein', 'Jugend', 'Fußball']);
    });

    it('collects the bommel and its sub-bommels for the transactions filter, only the bommel for a direct slice', () => {
        expect(subtreeBommelIds(findNode(root, '2')!)).toEqual([2, 4, 5]);
        expect(subtreeBommelIds(findNode(root, 'direct-2')!)).toEqual([2]);
    });
});

describe('geometry', () => {
    const root = buildSunburst(bommels, amounts)!;

    it('maps the focused bommel onto the full circle', () => {
        const jugend = findNode(root, '2')!;
        const view = viewOf(jugend);
        expect(angles(jugend, view)).toEqual({ a0: 0, a1: Math.PI * 2 });
        expect(angles(findNode(root, '3')!, view)).toEqual({ a0: Math.PI * 2, a1: Math.PI * 2 });
        expect(angles(findNode(root, '4')!, view).a1).toBeCloseTo(Math.PI * 2 * 0.48);
    });

    it('interpolates between two views', () => {
        expect(interpolateView({ x0: 0, x1: 1, depth: 0 }, { x0: 0.5, x1: 0.7, depth: 2 }, 0.5)).toEqual({ x0: 0.25, x1: 0.85, depth: 1 });
    });

    it('draws a ring segment, and a full ring as two closed circles', () => {
        expect(arcPath(0, Math.PI / 2, 10, 20)).toBe('M0.000,-20.000A20,20 0 0 1 20.000,0.000L10.000,0.000A10,10 0 0 0 0.000,-10.000Z');
        const ring = arcPath(0, Math.PI * 2, 10, 20);
        expect(ring.match(/Z/g)).toHaveLength(2);
    });
});
