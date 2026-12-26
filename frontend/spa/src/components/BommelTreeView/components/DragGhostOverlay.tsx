import { MutableRefObject, RefObject } from 'react';
import { createPortal } from 'react-dom';

import Emoji from '@/components/ui/Emoji';

interface DragGhostOverlayProps {
    name: string;
    emoji: string;
    /** Where the pointer is; the drag hook moves the ghost through `ghostRef` while it changes, without re-rendering */
    pointerRef: MutableRefObject<{ x: number; y: number }>;
    ghostRef: RefObject<HTMLDivElement | null>;
    isValidTarget: boolean | null;
}

export function DragGhostOverlay({ name, emoji, pointerRef, ghostRef, isValidTarget }: DragGhostOverlayProps) {
    return createPortal(
        <div
            ref={ghostRef}
            className="fixed z-[9999] pointer-events-none will-change-transform"
            style={{ transform: `translate(${pointerRef.current.x + 12}px, ${pointerRef.current.y + 12}px)`, top: 0, left: 0 }}
        >
            <div className="flex items-center gap-2 bg-white rounded-xl px-3 py-2 shadow-lg border border-purple-300 max-w-[180px]">
                {emoji && (
                    <span className="text-lg flex-shrink-0">
                        <Emoji emoji={emoji} />
                    </span>
                )}
                <span className="text-sm font-semibold text-gray-800 truncate">{name}</span>
                {isValidTarget !== null && <span className={`w-2.5 h-2.5 rounded-full flex-shrink-0 ${isValidTarget ? 'bg-green-500' : 'bg-red-500'}`} />}
            </div>
        </div>,
        document.body
    );
}
