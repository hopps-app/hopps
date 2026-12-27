import * as Tooltip from '@radix-ui/react-tooltip';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

/** How close (in px, on either side) the pointer has to come to the menu's edge for the button to show. */
const NEAR_EDGE_PX = 48;

type CollapseToggleProps = {
    collapsed: boolean;
    onToggle: () => void;
};

/**
 * Collapses or expands the menu: a round button on the menu's right edge, half way down. It shows while the pointer is near
 * that edge or the button has keyboard focus, and always on devices without a hovering pointer. Placed inside the menu's
 * `aside`, which it is positioned against.
 */
export function CollapseToggle({ collapsed, onToggle }: CollapseToggleProps) {
    const { t } = useTranslation();
    const buttonRef = useRef<HTMLButtonElement>(null);
    const [near, setNear] = useState(false);

    useEffect(() => {
        const handleMove = (event: PointerEvent) => {
            const button = buttonRef.current;
            if (!button) return;
            const rect = button.getBoundingClientRect();
            setNear(Math.abs(event.clientX - (rect.left + rect.width / 2)) <= NEAR_EDGE_PX);
        };
        const handleLeave = () => setNear(false);

        window.addEventListener('pointermove', handleMove, { passive: true });
        document.documentElement.addEventListener('pointerleave', handleLeave);
        return () => {
            window.removeEventListener('pointermove', handleMove);
            document.documentElement.removeEventListener('pointerleave', handleLeave);
        };
    }, []);

    const label = collapsed ? t('menu.expand') : t('menu.collapse');

    return (
        <Tooltip.Root>
            <Tooltip.Trigger asChild>
                <button
                    ref={buttonRef}
                    type="button"
                    onClick={onToggle}
                    aria-label={label}
                    data-testid="sidebar-collapse-toggle"
                    className={`
                        absolute right-0 top-1/2 z-20 flex h-7 w-7 -translate-y-1/2 translate-x-1/2 items-center justify-center
                        rounded-[var(--btn-radius)] border border-separator bg-background-secondary text-grey-800 shadow-md dark:text-grey-700
                        transition-opacity duration-150 hover:text-primary
                        focus-visible:opacity-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary
                        [@media(hover:none)]:opacity-100
                        ${near ? 'opacity-100' : 'opacity-0'}
                    `}
                >
                    {collapsed ? <ChevronRight className="h-4 w-4" aria-hidden="true" /> : <ChevronLeft className="h-4 w-4" aria-hidden="true" />}
                </button>
            </Tooltip.Trigger>
            <Tooltip.Portal>
                <Tooltip.Content
                    side="right"
                    sideOffset={8}
                    className="z-50 rounded-md bg-grey-black px-2.5 py-1.5 text-xs font-medium text-white shadow-lg animate-in fade-in-0 zoom-in-95"
                >
                    {label}
                    <Tooltip.Arrow className="fill-grey-black" />
                </Tooltip.Content>
            </Tooltip.Portal>
        </Tooltip.Root>
    );
}

export default CollapseToggle;
