import type { LucideIcon } from 'lucide-react';
import { KeyboardEvent, useRef } from 'react';

import { cn } from '@/lib/utils';

export interface PageTab<T extends string> {
    value: T;
    label: string;
    icon: LucideIcon;
}

interface PageTabsProps<T extends string> {
    tabs: PageTab<T>[];
    value: T;
    onChange: (value: T) => void;
    ariaLabel: string;
    /** Id prefix linking each tab to its panel (`${idPrefix}-panel`), so screen readers announce the pair. */
    idPrefix: string;
    className?: string;
}

/**
 * Tabs that switch between whole views of a page: icon and label, the active one in the brand colour with an
 * underline on a hairline across the page. Arrow keys, Home and End move between them (WAI-ARIA tabs pattern).
 */
export function PageTabs<T extends string>({ tabs, value, onChange, ariaLabel, idPrefix, className }: PageTabsProps<T>) {
    const refs = useRef<(HTMLButtonElement | null)[]>([]);

    const onKeyDown = (e: KeyboardEvent, index: number) => {
        const last = tabs.length - 1;
        const next = { ArrowRight: index === last ? 0 : index + 1, ArrowLeft: index === 0 ? last : index - 1, Home: 0, End: last }[e.key];
        if (next === undefined) {
            return;
        }
        e.preventDefault();
        refs.current[next]?.focus();
        onChange(tabs[next].value);
    };

    return (
        <div role="tablist" aria-label={ariaLabel} className={cn('flex gap-1 border-b border-[var(--border-soft)]', className)}>
            {tabs.map((tab, index) => {
                const active = tab.value === value;
                const Icon = tab.icon;
                return (
                    <button
                        key={tab.value}
                        ref={(el) => {
                            refs.current[index] = el;
                        }}
                        type="button"
                        role="tab"
                        id={`${idPrefix}-tab-${tab.value}`}
                        aria-selected={active}
                        aria-controls={`${idPrefix}-panel`}
                        tabIndex={active ? 0 : -1}
                        onClick={() => onChange(tab.value)}
                        onKeyDown={(e) => onKeyDown(e, index)}
                        className={cn(
                            '-mb-px flex items-center gap-2 rounded-t-lg border-b-[3px] px-4 pb-3 pt-2.5 text-[15px] font-bold transition-colors',
                            'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--purple-300)]',
                            active
                                ? 'border-[var(--primary)] text-[var(--purple-700)] dark:text-[var(--purple-800)]'
                                : 'border-transparent text-muted-foreground hover:border-[var(--border-soft)] hover:bg-[var(--surface-track)] hover:text-foreground'
                        )}
                    >
                        <Icon size={18} aria-hidden="true" />
                        {tab.label}
                    </button>
                );
            })}
        </div>
    );
}

export default PageTabs;
