import { cn } from '@/lib/utils';

export interface SegmentedOption<T extends string> {
    value: T;
    label: string;
}

interface SegmentedControlProps<T extends string> {
    options: SegmentedOption<T>[];
    value: T;
    onChange: (value: T) => void;
    ariaLabel: string;
    className?: string;
}

/**
 * Single choice among a few options, as a track with the chosen segment raised: the look of the status filter, but
 * exactly one segment is always selected (radio semantics).
 */
export function SegmentedControl<T extends string>({ options, value, onChange, ariaLabel, className }: SegmentedControlProps<T>) {
    return (
        <div
            role="radiogroup"
            aria-label={ariaLabel}
            className={cn('inline-flex h-10 items-center gap-0.5 p-1', className)}
            style={{ background: 'var(--surface-track)', borderRadius: 12 }}
        >
            {options.map((option) => {
                const on = option.value === value;
                return (
                    <button
                        key={option.value}
                        type="button"
                        role="radio"
                        aria-checked={on}
                        onClick={() => onChange(option.value)}
                        className="inline-flex h-8 items-center px-3.5 font-bold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--purple-300)]"
                        style={{
                            fontSize: 13.5,
                            borderRadius: 'var(--btn-radius)',
                            color: on ? 'var(--foreground)' : 'var(--muted-foreground)',
                            background: on ? 'var(--background-secondary)' : 'transparent',
                            boxShadow: on ? 'var(--shadow-sm)' : 'none',
                        }}
                    >
                        {option.label}
                    </button>
                );
            })}
        </div>
    );
}

export default SegmentedControl;
