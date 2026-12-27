import type { ButtonHTMLAttributes, ReactNode } from 'react';

type Tone = 'plain' | 'quiet' | 'pp' | 'neg' | 'warn';

const TONES: Record<Tone, string> = {
    plain: 'bg-surface border border-line-2 text-ink-2 hover:border-ink-3 hover:text-ink',
    quiet: 'border border-transparent bg-transparent text-ink-2 hover:bg-surface-2 hover:text-ink',
    pp: 'bg-pp-tint border border-transparent text-pp-ink hover:brightness-95',
    neg: 'bg-neg-bg border border-transparent text-neg-ink hover:brightness-95',
    warn: 'bg-warn-bg border border-transparent text-warn-ink hover:brightness-95',
};

interface ChipProps extends ButtonHTMLAttributes<HTMLButtonElement> {
    tone?: Tone;
    icon?: ReactNode;
}

/** A pill button: starter questions, "Ausführlicher erklären", "Erneut versuchen" and later the report buttons. */
export function Chip({ tone = 'plain', icon, children, className = '', ...rest }: ChipProps) {
    return (
        <button
            type="button"
            className={`inline-flex cursor-pointer items-center gap-1.5 rounded-lg px-[11px] py-1.5 max-md:min-h-11 text-left text-[0.8125rem] leading-[1.35] font-semibold focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none disabled:cursor-default disabled:opacity-50 ${TONES[tone]} ${className}`}
            {...rest}
        >
            {icon}
            {children}
        </button>
    );
}
