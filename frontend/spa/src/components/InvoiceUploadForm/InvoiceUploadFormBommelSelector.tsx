'use client';

import { CheckIcon, ChevronDownIcon } from '@radix-ui/react-icons';
import { X } from 'lucide-react';
import { FC, memo, useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList } from '@/components/ui/Command';
import Emoji from '@/components/ui/Emoji';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/shadecn/Popover';
import { cn } from '@/lib/utils';
import { useBommelsStore } from '@/store/bommels/bommelsStore';
import { useStore } from '@/store/store';

// The most recent bommel *choice* is remembered across forms so that assigning several receipts/transactions in a row
// doesn't require re-picking (or re-clearing) the bommel every time. The choice is cached including the explicit
// "no bommel" state, so clearing the field is remembered too. Forms opt in to pre-selecting it via `getCachedBommelId`.
// Bommels belong to one organization, so the choice is kept per organization: after a switch, a pick from the other
// organization must never be pre-filled (the backend would reject it).
const LAST_BOMMEL_KEY_PREFIX = 'hopps.lastBommelId.';

/** The storage key of the current organization, or undefined while it is not known yet. */
function lastBommelKey(): string | undefined {
    const slug = useStore.getState().organization?.slug;
    return slug ? LAST_BOMMEL_KEY_PREFIX + slug : undefined;
}

/** False only when the bommel tree of the current organization is loaded and does not contain the bommel. */
function inCurrentTree(id: number): boolean {
    const organizationId = useStore.getState().organization?.id;
    const { organizationId: treeOrganizationId, allBommels, isLoading } = useBommelsStore.getState();
    if (organizationId == null || treeOrganizationId !== organizationId || isLoading || allBommels.length === 0) return true;
    return allBommels.some((bommel) => bommel.id === id);
}

/**
 * The cached bommel choice in the current organization, distinguishing three states:
 * - a positive number → the last picked bommel id,
 * - `null` → the user explicitly cleared the field (an empty choice was cached),
 * - `undefined` → nothing cached yet (or the cached bommel is not in this organization's tree).
 */
export function getCachedBommelId(): number | null | undefined {
    const key = lastBommelKey();
    if (!key) return undefined;
    try {
        const raw = localStorage.getItem(key);
        if (raw === null) return undefined;
        if (raw === '') return null;
        const id = Number(raw);
        return Number.isFinite(id) && id > 0 && inCurrentTree(id) ? id : undefined;
    } catch {
        return undefined;
    }
}

/** Backward-compatible accessor: the cached bommel id, or `null` when the cache is empty or unset. */
export function getLastBommelId(): number | null {
    const cached = getCachedBommelId();
    return typeof cached === 'number' ? cached : null;
}

/** Persists the bommel choice for the current organization — a positive id, or an empty string for a cleared field. */
export function cacheBommelChoice(id: number | null | undefined): void {
    const key = lastBommelKey();
    if (!key) return;
    try {
        localStorage.setItem(key, id != null && id > 0 ? String(id) : '');
    } catch {
        // storage unavailable — just skip remembering
    }
}

type InvoiceUploadFormBommelSelectorprops = {
    value?: number | null;
    onChange: (id: number | null | undefined) => void;
    disabled?: boolean;
    error?: boolean;
};

const InvoiceUploadFormBommelSelector: FC<InvoiceUploadFormBommelSelectorprops> = ({ value, onChange, disabled, error }) => {
    const { allBommels } = useBommelsStore();
    const { t } = useTranslation();

    const [open, setOpen] = useState(false);

    // Find the selected bommel based on the value prop
    const selectedBommel = value ? (allBommels.find((b) => b.id === value) ?? null) : null;

    const onBommelSelected = useCallback(
        (currentValue: string) => {
            const searchedBommel = allBommels.find((bomm) => bomm?.name?.toLowerCase() === currentValue.toLowerCase()) || null;

            if (searchedBommel) {
                onChange(searchedBommel.id);
                // Remember this pick so the next form can pre-select the same bommel.
                cacheBommelChoice(searchedBommel.id);
            }

            setOpen(false);
        },
        [allBommels, onChange]
    );

    const onDeselectBommel = useCallback(() => {
        onChange(null);
        // Remember the cleared state too, so the next form starts empty instead of re-applying the old pick.
        cacheBommelChoice(null);
    }, [onChange]);

    return (
        <div className="flex items-center w-full">
            <Popover open={open} onOpenChange={setOpen}>
                <PopoverTrigger asChild>
                    <button
                        type="button"
                        disabled={disabled}
                        className={cn(
                            'flex items-center w-full h-10 justify-between text-sm border border-[#d1d5db] dark:border-gray-700 rounded-xl px-3 py-3 text-left cursor-pointer bg-white dark:bg-[var(--purple-50)] text-[var(--font-color)]',
                            !selectedBommel && !disabled && 'hover:border-[var(--purple-500)] hover:text-[var(--purple-500)]',
                            'transition-colors focus:ring-primary focus:outline-none',
                            'disabled:cursor-not-allowed disabled:opacity-50',
                            !selectedBommel && 'text-[#666] dark:text-gray-400',
                            selectedBommel && !disabled && 'rounded-r-none border-r-0',
                            error && 'border-red-500 focus:border-red-500'
                        )}
                        aria-haspopup="listbox"
                        aria-expanded={open}
                        aria-label={selectedBommel ? `${t('bommel.select')}: ${selectedBommel.name}` : t('bommel.select')}
                    >
                        <span className="flex items-center gap-2">
                            {selectedBommel?.emoji && <Emoji emoji={selectedBommel.emoji} className="text-lg" />}
                            {selectedBommel ? selectedBommel.name : t('invoiceUpload.selectBommel')}
                        </span>
                        {!selectedBommel && <ChevronDownIcon className="ml-2 h-4 w-4 shrink-0 text-[#666] dark:text-gray-400" aria-hidden="true" />}
                    </button>
                </PopoverTrigger>
                <PopoverContent className="w-full p-0">
                    <Command>
                        <CommandInput placeholder={`${t('common.search')}`} className="h-9" />
                        <CommandList>
                            <CommandEmpty>{t('bommel.empty')}</CommandEmpty>
                            <CommandGroup>
                                {allBommels.map((bommel) => (
                                    <CommandItem key={bommel.id} value={bommel.name} onSelect={(currentValue) => onBommelSelected(currentValue)}>
                                        {bommel.emoji && <Emoji emoji={bommel.emoji} className="text-base" />}
                                        {bommel.name}
                                        <CheckIcon
                                            className={cn('ml-auto', selectedBommel?.name === bommel.name ? 'opacity-100' : 'opacity-0')}
                                            aria-hidden="true"
                                        />
                                    </CommandItem>
                                ))}
                            </CommandGroup>
                        </CommandList>
                    </Command>
                </PopoverContent>
            </Popover>
            {selectedBommel && !disabled && (
                <button
                    type="button"
                    onClick={(e) => {
                        e.stopPropagation();
                        onDeselectBommel();
                    }}
                    className={cn(
                        'flex items-center h-10 py-3 px-3 border border-l-0 border-[#d1d5db] dark:border-gray-700 bg-white dark:bg-[var(--purple-50)] rounded-r-xl transition-colors',
                        error && 'border-red-500'
                    )}
                    aria-label={t('common.delete')}
                >
                    <X className="w-4 h-4 text-[var(--purple-500)]" aria-hidden="true" />
                </button>
            )}
        </div>
    );
};

export default memo(InvoiceUploadFormBommelSelector);
