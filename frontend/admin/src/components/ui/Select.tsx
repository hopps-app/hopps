import { Check, ChevronDown } from 'lucide-react';

import { BaseDropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/shadecn/BaseDropdownMenu';
import { cn } from '@/lib/utils';

export type SelectItem = { label: string; value: string };

type SelectProps = {
    value: string;
    items: SelectItem[];
    onValueChanged: (value: string) => void;
    /** Accessible name of the field when there is no visible label next to it. */
    ariaLabel?: string;
    disabled?: boolean;
    className?: string;
    /** Opens the list as soon as the field is shown, e.g. for a field that replaces a button. */
    defaultOpen?: boolean;
    /** Called when the list opens or closes. */
    onOpenChange?: (open: boolean) => void;
    autoFocus?: boolean;
};

/**
 * A field that opens a list, like the Select of the SPA: the same height, hairline border and soft purple tint while
 * open, with the chosen entry checked on the right. Built on the dropdown menu, so it needs no extra dependency.
 */
export default function Select({ value, items, onValueChanged, ariaLabel, disabled, className, defaultOpen, onOpenChange, autoFocus }: SelectProps) {
    const current = items.find((item) => item.value === value);

    return (
        <BaseDropdownMenu defaultOpen={defaultOpen} onOpenChange={onOpenChange}>
            <DropdownMenuTrigger asChild disabled={disabled}>
                <button
                    type="button"
                    aria-label={ariaLabel}
                    autoFocus={autoFocus}
                    className={cn(
                        'flex h-10 w-full cursor-pointer items-center justify-between gap-2 whitespace-nowrap rounded-xl border border-[#E0E0E6] bg-white px-3 text-left text-sm text-ink outline-none transition-colors',
                        'focus-visible:border-(--pp) focus-visible:ring-2 focus-visible:ring-(--pp-tint)',
                        'data-[state=open]:border-(--pp) data-[state=open]:ring-2 data-[state=open]:ring-(--pp-tint)',
                        'disabled:cursor-not-allowed disabled:opacity-50',
                        className
                    )}
                >
                    <span className="truncate">{current?.label ?? ''}</span>
                    <ChevronDown size={16} className="shrink-0 text-[#666]" aria-hidden="true" />
                </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent
                align="start"
                sideOffset={6}
                className="max-h-72 w-[var(--radix-dropdown-menu-trigger-width)] overflow-y-auto rounded-xl border-[#E9E9EE] p-1"
            >
                {items.map((item) => (
                    <DropdownMenuItem key={item.value} onSelect={() => onValueChanged(item.value)} className="justify-between rounded-lg px-2 py-1.5">
                        <span>{item.label}</span>
                        {item.value === value && <Check size={16} aria-hidden="true" />}
                    </DropdownMenuItem>
                ))}
            </DropdownMenuContent>
        </BaseDropdownMenu>
    );
}
