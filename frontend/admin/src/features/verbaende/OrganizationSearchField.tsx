import { Check, Loader2, Search, X } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { searchAttachableOrganizations } from './api';
import type { OrganizationRef } from './types';

type OrganizationSearchFieldProps = {
    label: string;
    selected: OrganizationRef | null;
    onSelect: (organization: OrganizationRef | null) => void;
    disabled?: boolean;
};

/** How long typing has to pause before the server is asked. */
const DEBOUNCE_MS = 250;

/**
 * Picks an organization without an association by searching for its name or slug. The server searches and returns a
 * short list plus the number of all matches, so the field stays fast with thousands of organizations: it never loads
 * them all. Arrow keys move through the matches, Enter picks one, Escape closes the list.
 */
export default function OrganizationSearchField({ label, selected, onSelect, disabled }: OrganizationSearchFieldProps) {
    const { t, i18n } = useTranslation();
    const inputId = useId();
    const listId = useId();
    const inputRef = useRef<HTMLInputElement>(null);
    const listRef = useRef<HTMLUListElement>(null);
    const changeRef = useRef<HTMLButtonElement>(null);
    const request = useRef(0);

    const [query, setQuery] = useState('');
    const [open, setOpen] = useState(false);
    const [matches, setMatches] = useState<OrganizationRef[] | null>(null);
    const [total, setTotal] = useState(0);
    const [loading, setLoading] = useState(true);
    const [failed, setFailed] = useState(false);
    const [active, setActive] = useState(0);

    useEffect(() => {
        if (selected) return;
        const current = ++request.current;
        // The first list (nothing typed yet) loads at once; typing waits for a pause.
        const timer = setTimeout(
            () => {
                searchAttachableOrganizations(query)
                    .then((result) => {
                        // A slower, older answer must not replace a newer one.
                        if (current !== request.current) return;
                        setMatches(result.organizations);
                        setTotal(result.total);
                        setActive(0);
                        setFailed(false);
                        setLoading(false);
                    })
                    .catch((e) => {
                        if (current !== request.current) return;
                        console.error('Failed to search organizations:', e);
                        setFailed(true);
                        setLoading(false);
                    });
            },
            query === '' ? 0 : DEBOUNCE_MS
        );
        return () => clearTimeout(timer);
    }, [query, selected]);

    // Keeps the option the arrow keys moved to in view.
    useEffect(() => {
        listRef.current?.querySelector('[aria-selected="true"]')?.scrollIntoView({ block: 'nearest' });
    }, [active]);

    const pick = (organization: OrganizationRef) => {
        onSelect(organization);
        setOpen(false);
        // The input is gone once something is chosen; keep the keyboard focus in the field.
        requestAnimationFrame(() => changeRef.current?.focus());
    };

    const clear = () => {
        onSelect(null);
        setQuery('');
        setLoading(true);
        setOpen(true);
        // The input is rendered again only after the selection is gone.
        requestAnimationFrame(() => inputRef.current?.focus());
    };

    const onKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
        const count = matches?.length ?? 0;
        if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
            e.preventDefault();
            if (!open) {
                setOpen(true);
            } else if (count > 0) {
                setActive((i) => (e.key === 'ArrowDown' ? (i + 1) % count : (i - 1 + count) % count));
            }
        } else if (e.key === 'Enter') {
            // Enter picks a match; it must not send the form with nothing chosen.
            e.preventDefault();
            if (open && matches?.[active]) pick(matches[active]);
        } else if (e.key === 'Escape' && open) {
            // Closes the list only; a second Escape closes the dialog.
            e.stopPropagation();
            e.nativeEvent.stopImmediatePropagation();
            setOpen(false);
        }
    };

    if (selected) {
        return (
            <div>
                <span className="block text-[13px] font-semibold text-ink mb-1.5">{label}</span>
                <div className="input flex items-center gap-2.5">
                    <Check size={17} className="text-pp-ink shrink-0" aria-hidden="true" />
                    <span className="min-w-0 flex-1">
                        <span className="block truncate font-semibold text-ink">{selected.name}</span>
                        <span className="block truncate text-[12.5px] text-ink-2">{selected.slug}</span>
                    </span>
                    <button
                        ref={changeRef}
                        type="button"
                        className="icbtn !w-8 !h-8 shrink-0"
                        disabled={disabled}
                        onClick={clear}
                        aria-label={t('verbaende.organizations.search.change', { name: selected.name })}
                        title={t('verbaende.organizations.search.change', { name: selected.name })}
                    >
                        <X size={16} />
                    </button>
                </div>
            </div>
        );
    }

    const shown = matches?.length ?? 0;
    const formatted = (n: number) => new Intl.NumberFormat(i18n.language).format(n);
    let status: string;
    if (failed) status = t('verbaende.errors.loadOrganizations');
    else if (matches === null) status = t('common.loading');
    else if (shown === 0)
        status = query.trim() === '' ? t('verbaende.organizations.noneFree') : t('verbaende.organizations.search.none', { query: query.trim() });
    else if (total > shown) status = t('verbaende.organizations.search.more', { shown: formatted(shown), total: formatted(total) });
    else status = t('verbaende.organizations.search.count', { count: total, formatted: formatted(total) });

    return (
        <div
            onBlur={(e) => {
                // Close when focus leaves the field and its list.
                if (!e.currentTarget.contains(e.relatedTarget)) setOpen(false);
            }}
        >
            <label htmlFor={inputId} className="block text-[13px] font-semibold text-ink mb-1.5">
                {label}
            </label>
            <div className="relative">
                <Search size={17} className="absolute left-3 top-1/2 -translate-y-1/2 text-ink-3 pointer-events-none" aria-hidden="true" />
                <input
                    ref={inputRef}
                    id={inputId}
                    className="input input--prefix pr-10"
                    type="text"
                    role="combobox"
                    aria-expanded={open}
                    aria-controls={listId}
                    aria-autocomplete="list"
                    aria-activedescendant={open && matches?.[active] ? `${listId}-${matches[active].id}` : undefined}
                    autoComplete="off"
                    autoFocus
                    disabled={disabled}
                    placeholder={t('verbaende.organizations.search.placeholder')}
                    value={query}
                    onChange={(e) => {
                        setQuery(e.target.value);
                        setLoading(true);
                        setOpen(true);
                    }}
                    onFocus={() => setOpen(true)}
                    onClick={() => setOpen(true)}
                    onKeyDown={onKeyDown}
                />
                {loading && <Loader2 size={16} className="absolute right-3.5 top-1/2 -mt-2 animate-spin text-ink-3" aria-hidden="true" />}
            </div>

            {open && (
                <div className="mt-1.5 rounded-xl border border-line-2 bg-surface overflow-hidden">
                    <ul ref={listRef} id={listId} role="listbox" aria-label={label} className="max-h-[236px] overflow-y-auto">
                        {(matches ?? []).map((o, i) => (
                            <li
                                key={o.id}
                                id={`${listId}-${o.id}`}
                                role="option"
                                aria-selected={i === active}
                                className={`flex items-baseline gap-2 px-3.5 py-2 cursor-pointer text-[14px] ${i === active ? 'bg-pp-tint' : ''}`}
                                // mousedown, not click: the input must not lose focus (and close the list) first
                                onMouseDown={(e) => {
                                    e.preventDefault();
                                    pick(o);
                                }}
                                onMouseEnter={() => setActive(i)}
                            >
                                <span className="truncate font-semibold text-ink">{o.name}</span>
                                <span className="truncate text-[12.5px] text-ink-2">{o.slug}</span>
                            </li>
                        ))}
                    </ul>
                    <p
                        role="status"
                        className={`px-3.5 py-2 text-[12.5px] ${failed ? 'text-neg-ink' : 'text-ink-2'} ${shown > 0 ? 'border-t border-line-2' : ''}`}
                    >
                        {status}
                    </p>
                </div>
            )}
        </div>
    );
}
