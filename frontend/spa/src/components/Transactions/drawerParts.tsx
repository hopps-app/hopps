import { Check } from 'lucide-react';
import { useRef, type KeyboardEvent, type ReactNode } from 'react';

import { DIRECTION_ICONS } from '@/components/Transactions/TxIcon';
import { HintTooltip } from '@/components/ui/HintTooltip';
import { cn } from '@/lib/utils';

// Building blocks shared by the transaction drawer and the receipt drawer, so both forms look the same.

// Field label above an input: small, heavy, uppercase.
export const labelCls = 'text-[12px] font-extrabold uppercase tracking-[0.04em] text-[var(--ink-faint)]';
export const inputCls =
    'h-10 w-full rounded-xl border border-border-soft bg-[var(--background-secondary)] px-3.5 text-[14px] text-foreground placeholder:text-muted-foreground transition-shadow focus:border-primary focus:outline-none focus:ring-[3px] focus:ring-[var(--accent-surface)]';

// Focus look of a picker trigger (bommel, category value): purple while its list is open or it has keyboard focus, not
// after a mouse pick hands the focus back. Wins over the orange "missing" border, so the field being edited is purple.
export const pickerFocusCls =
    'focus:outline-none focus-visible:border-primary focus-visible:ring-[3px] focus-visible:ring-[var(--accent-surface)] focus-visible:ring-offset-0 data-[state=open]:border-primary data-[state=open]:ring-[3px] data-[state=open]:ring-[var(--accent-surface)]';

// An input whose value is wrong, not just missing (e.g. an amount that is not a number): red, also while focused.
export const errorInputCls =
    'border-[var(--negative)] focus:border-[var(--negative)] ring-[3px] ring-[color-mix(in_oklch,var(--negative)_18%,transparent)] focus:ring-[color-mix(in_oklch,var(--negative)_18%,transparent)]';

// A validation hint under a field hides while that field is being edited (focused input or open picker). The field and
// its hint share a `group/field` wrapper.
export const hideWhileEditingCls = 'group-has-[:focus-visible]/field:hidden group-has-[[data-state=open]]/field:hidden';

// Footer buttons. Height and type size follow the design system's default button.
export const footerBtn = 'h-[42px] gap-2 rounded-[var(--btn-radius)] px-5 text-[14.5px] font-bold';
export const outlineBtn = 'border border-border-soft text-foreground hover:bg-[var(--background-secondary)]';

export function Field({ label, children }: { label: ReactNode; children: ReactNode }) {
    return (
        <div className="flex min-w-0 flex-col gap-[7px]">
            <span className={labelCls}>{label}</span>
            {children}
        </div>
    );
}

// Direction options of the edit forms; the arrows come from DIRECTION_ICONS so they match the rest of the app.
export const DIRECTIONS = [
    { id: 'expense', Icon: DIRECTION_ICONS.expense, ink: 'var(--negative)', tint: 'var(--negative-surface)' },
    { id: 'income', Icon: DIRECTION_ICONS.income, ink: 'var(--positive)', tint: 'var(--positive-surface)' },
] as const;

export type DirectionId = (typeof DIRECTIONS)[number]['id'];

/**
 * Ausgabe / Einnahme toggle at the top of an edit form: two cards acting as a radio group. The selected card shows the
 * direction colour, a stronger border and a checkmark, so the state does not rely on colour alone. The short
 * explanation ("Geld ausgegeben") sits in a tooltip. Arrow keys switch the selection.
 */
export function DirectionCards({
    value,
    onChange,
    labels,
    hints,
    ariaLabel,
}: {
    value: DirectionId;
    onChange: (id: DirectionId) => void;
    labels: Record<DirectionId, string>;
    hints?: Record<DirectionId, string>;
    ariaLabel: string;
}) {
    const refs = useRef<Partial<Record<DirectionId, HTMLButtonElement | null>>>({});

    function onKeyDown(e: KeyboardEvent<HTMLDivElement>) {
        if (!['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(e.key)) return;
        e.preventDefault();
        const next: DirectionId = value === 'expense' ? 'income' : 'expense';
        onChange(next);
        refs.current[next]?.focus();
    }

    return (
        <div role="radiogroup" aria-label={ariaLabel} onKeyDown={onKeyDown} className="flex gap-2">
            {DIRECTIONS.map(({ id, Icon, ink, tint }) => {
                const on = value === id;
                const card = (
                    <button
                        ref={(el) => {
                            refs.current[id] = el;
                        }}
                        type="button"
                        role="radio"
                        aria-checked={on}
                        tabIndex={on ? 0 : -1}
                        onClick={() => onChange(id)}
                        className={cn(
                            'flex min-h-[60px] w-full items-center gap-3 rounded-[12px] border px-4 py-3 text-left transition-colors duration-150 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2',
                            !on && 'hover:border-[var(--border-strong)] hover:bg-[var(--surface-sunken)]'
                        )}
                        style={{
                            background: on ? tint : 'var(--background-secondary)',
                            borderColor: on ? ink : 'var(--border-soft)',
                            outlineColor: ink,
                        }}
                    >
                        <span
                            className="grid h-8 w-8 flex-shrink-0 place-items-center rounded-[8px]"
                            style={{
                                background: on ? `color-mix(in oklch, ${ink} 14%, ${tint})` : 'var(--surface-sunken)',
                                color: on ? ink : 'var(--ink-faint)',
                            }}
                        >
                            <Icon size={16} />
                        </span>
                        <span className="text-[15px] font-semibold" style={{ color: on ? ink : 'var(--muted-foreground)' }}>
                            {labels[id]}
                        </span>
                        {on && <Check size={16} strokeWidth={2.5} className="ml-auto flex-shrink-0" style={{ color: ink }} />}
                    </button>
                );
                return hints ? (
                    <HintTooltip key={id} content={hints[id]} className="flex-1">
                        {card}
                    </HintTooltip>
                ) : (
                    <div key={id} className="flex flex-1">
                        {card}
                    </div>
                );
            })}
        </div>
    );
}

/**
 * Label and value rows in a card, as in the read view of the drawers. `children` is a stacked section below the rows
 * (a label above a longer text), inside the same card.
 */
export function DetailCard({ rows, className, children }: { rows: [string, ReactNode][]; className?: string; children?: ReactNode }) {
    return (
        <div
            className={cn('rounded-[var(--r-card)] px-[18px] py-1.5', className)}
            style={{ background: 'var(--background-secondary)', boxShadow: 'var(--shadow-md)' }}
        >
            {rows.map(([label, value]) => (
                <div key={label} className="flex items-center justify-between gap-4 border-b border-border-soft py-[13px] last:border-b-0">
                    <span className="text-[13.5px] font-semibold text-muted-foreground">{label}</span>
                    <span className="text-right text-[14px] font-bold text-foreground">{value}</span>
                </div>
            ))}
            {children}
        </div>
    );
}
