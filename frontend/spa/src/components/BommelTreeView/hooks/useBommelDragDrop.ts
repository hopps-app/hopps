import { useCallback, useRef, useState } from 'react';

import { BommelTreeNodeModel } from '@/components/BommelTreeView/BommelTreeNodeModel';

/** Where on the card under the pointer a drop lands: before or after it among its siblings, or below it as a child */
export type DropZone = 'before' | 'child' | 'after';

/** Where a dragged Bommel ends up: under `parentId`, at `index` among its siblings (last when not set) */
export interface DropPlacement {
    parentId: number;
    index?: number;
}

interface DragState {
    isDragging: boolean;
    draggedNodeId: number | null;
    draggedNodeName: string;
    draggedNodeEmoji: string;
    hoverTargetId: number | null;
    hoverZone: DropZone;
    /** The placement a drop would result in; null when the hovered spot is not a valid drop */
    hoverPlacement: DropPlacement | null;
}

interface DragResult extends DropPlacement {
    draggedNodeId: number;
}

const DRAG_THRESHOLD = 5;

const initialState: DragState = {
    isDragging: false,
    draggedNodeId: null,
    draggedNodeName: '',
    draggedNodeEmoji: '',
    hoverTargetId: null,
    hoverZone: 'child',
    hoverPlacement: null,
};

function getDescendantIds(parentId: number, allBommels: BommelTreeNodeModel[]): Set<number> {
    const ids = new Set<number>();
    const children = allBommels.filter((b) => b.parent === parentId);
    children.forEach((child) => {
        ids.add(child.id as number);
        const childDescendants = getDescendantIds(child.id as number, allBommels);
        childDescendants.forEach((id) => ids.add(id));
    });
    return ids;
}

/**
 * What dropping `draggedId` on the given zone of the target card does, or null when that is not allowed or changes
 * nothing. The tree's nodes are in sibling order; parent 0 stands for the root.
 */
export function resolvePlacement(draggedId: number, targetId: number, zone: DropZone, allBommels: BommelTreeNodeModel[]): DropPlacement | null {
    const dragged = allBommels.find((b) => b.id === draggedId);
    const target = allBommels.find((b) => b.id === targetId);
    if (!dragged || !target || draggedId === targetId) return null;
    // Neither a Bommel itself nor one of its sub-Bommels can become its parent or neighbour
    if (getDescendantIds(draggedId, allBommels).has(targetId)) return null;

    const rootId = allBommels.find((b) => b.data?.isRoot)?.id as number | undefined;
    const currentParent = dragged.parent === 0 ? rootId : dragged.parent;

    if (zone === 'child' || target.data?.isRoot) {
        return currentParent === targetId ? null : { parentId: targetId };
    }

    const siblingsOf = (parent: number | string) => allBommels.filter((b) => b.parent === parent && !b.data?.isRoot);
    const index = siblingsOf(target.parent)
        .filter((b) => b.id !== draggedId)
        .findIndex((b) => b.id === targetId);
    const insertAt = index + (zone === 'after' ? 1 : 0);

    // Dropped back where it already is
    if (dragged.parent === target.parent && siblingsOf(target.parent).findIndex((b) => b.id === draggedId) === insertAt) return null;

    return { parentId: (target.parent === 0 ? rootId : target.parent) as number, index: insertAt };
}

export function useBommelDragDrop(allBommels: BommelTreeNodeModel[]) {
    const [dragState, setDragState] = useState<DragState>(initialState);
    const pointerStartRef = useRef<{ x: number; y: number } | null>(null);
    const pendingDragRef = useRef<{ nodeId: number; name: string; emoji: string; parentId: number } | null>(null);
    const thresholdMetRef = useRef(false);
    // The pointer moves the ghost directly: keeping it in state would re-render the whole tree on every move
    const pointerRef = useRef({ x: 0, y: 0 });
    const ghostRef = useRef<HTMLDivElement | null>(null);

    const startDrag = useCallback((nodeId: number, name: string, emoji: string, parentId: number, clientX: number, clientY: number) => {
        pointerStartRef.current = { x: clientX, y: clientY };
        pendingDragRef.current = { nodeId, name, emoji, parentId };
        thresholdMetRef.current = false;
    }, []);

    const updateDrag = useCallback(
        (clientX: number, clientY: number) => {
            if (!pendingDragRef.current) return;
            pointerRef.current = { x: clientX, y: clientY };

            if (!thresholdMetRef.current) {
                const start = pointerStartRef.current!;
                const dx = clientX - start.x;
                const dy = clientY - start.y;
                if (Math.sqrt(dx * dx + dy * dy) < DRAG_THRESHOLD) return;
                thresholdMetRef.current = true;

                const { nodeId, name, emoji } = pendingDragRef.current;

                setDragState({
                    isDragging: true,
                    draggedNodeId: nodeId,
                    draggedNodeName: name,
                    draggedNodeEmoji: emoji,
                    hoverTargetId: null,
                    hoverZone: 'child',
                    hoverPlacement: null,
                });
            }
            pointerRef.current = { x: clientX, y: clientY };
            ghostRef.current?.style.setProperty('transform', `translate(${clientX + 12}px, ${clientY + 12}px)`);
        },
        [allBommels]
    );

    const setHoverTarget = useCallback(
        (targetId: number | null, zone: DropZone = 'child') => {
            setDragState((prev) => {
                if (!prev.isDragging || (prev.hoverTargetId === targetId && prev.hoverZone === zone)) return prev;
                const hoverPlacement = targetId === null ? null : resolvePlacement(prev.draggedNodeId!, targetId, zone, allBommels);
                return { ...prev, hoverTargetId: targetId, hoverZone: zone, hoverPlacement };
            });
        },
        [allBommels]
    );

    const endDrag = useCallback((): DragResult | null => {
        const { isDragging, draggedNodeId, hoverPlacement } = dragState;
        pendingDragRef.current = null;
        pointerStartRef.current = null;
        thresholdMetRef.current = false;
        setDragState(initialState);

        if (!isDragging || draggedNodeId === null || hoverPlacement === null) return null;

        return { draggedNodeId, ...hoverPlacement };
    }, [dragState]);

    const cancelDrag = useCallback(() => {
        pendingDragRef.current = null;
        pointerStartRef.current = null;
        thresholdMetRef.current = false;
        setDragState(initialState);
    }, []);

    const hasPendingDrag = useCallback(() => pendingDragRef.current !== null, []);

    return {
        dragState,
        pointerRef,
        ghostRef,
        startDrag,
        updateDrag,
        setHoverTarget,
        endDrag,
        cancelDrag,
        hasPendingDrag,
    };
}
