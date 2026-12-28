import { useEffect, useId, useState } from 'react';
import type { KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';

import { fetchSimilarFaq } from './api';
import type { SimilarFaq } from './types';

const MIN_CHARS = 8;
const PAUSE_MS = 500;

type Props = {
    value: string;
    onChange: (value: string) => void;
    /** The entry being edited, which is not its own neighbor. */
    exclude?: string;
    /** Off while the question is the one the entry already has: only a new or changed question is checked. */
    suggest: boolean;
    /** Opens the chosen entry. */
    onPick: (id: string) => void;
};

/**
 * The text field of the question. While a new or changed question is typed, entries that ask almost the same open as a
 * list at the field, so the team adds a variant there instead of a duplicate. The search waits for a pause in typing.
 * It is only a hint: a failed search shows nothing, and the list closes on Escape or when the field is left.
 */
export default function QuestionInput({ value, onChange, exclude, suggest, onPick }: Props) {
    const { t } = useTranslation();
    const listId = useId();
    const [found, setFound] = useState<SimilarFaq[]>([]);
    const [dismissed, setDismissed] = useState(false);
    const [active, setActive] = useState(-1);
    const query = value.trim();
    const searching = suggest && query.length >= MIN_CHARS;

    useEffect(() => {
        if (!searching) return;
        let cancelled = false;
        const timer = setTimeout(() => {
            fetchSimilarFaq(query, exclude)
                .then((matches) => {
                    if (cancelled) return;
                    setFound(matches);
                    setActive(-1);
                })
                .catch((e) => {
                    console.error('Failed to look for similar entries:', e);
                    if (!cancelled) setFound([]);
                });
        }, PAUSE_MS);
        return () => {
            cancelled = true;
            clearTimeout(timer);
        };
    }, [query, exclude, searching]);

    // A text that is too short, or an unchanged question, shows nothing, whatever the last search found
    const open = searching && !dismissed && found.length > 0;

    const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
        if (!open) return;
        if (e.key === 'ArrowDown') {
            e.preventDefault();
            setActive((i) => (i + 1) % found.length);
        } else if (e.key === 'ArrowUp') {
            e.preventDefault();
            setActive((i) => (i <= 0 ? found.length - 1 : i - 1));
        } else if (e.key === 'Enter' && active >= 0) {
            e.preventDefault();
            onPick(found[active].id);
        } else if (e.key === 'Escape') {
            // Closes the list only; the drawer stays open
            e.stopPropagation();
            setDismissed(true);
        }
    };

    return (
        <div className="relative" onBlur={(e) => !e.currentTarget.contains(e.relatedTarget) && setDismissed(true)}>
            <input
                className="input"
                role="combobox"
                aria-expanded={open}
                aria-controls={listId}
                aria-autocomplete="list"
                aria-activedescendant={active >= 0 ? `${listId}-${active}` : undefined}
                value={value}
                onChange={(e) => {
                    onChange(e.target.value);
                    setDismissed(false);
                }}
                onFocus={() => setDismissed(false)}
                onKeyDown={onKeyDown}
            />
            {open && (
                <div className="absolute left-0 right-0 top-full z-20 mt-1.5 overflow-hidden rounded-[var(--r-sm)] border border-line bg-surface shadow-lg">
                    <div className="border-b border-line px-3.5 py-2 text-[12.5px] font-bold text-ink-2">{t('faq.similar.title')}</div>
                    <ul id={listId} role="listbox" aria-label={t('faq.similar.title')}>
                        {found.map((match, index) => (
                            <li
                                key={match.id}
                                id={`${listId}-${index}`}
                                role="option"
                                aria-selected={index === active}
                                className={`flex cursor-pointer items-baseline justify-between gap-3 px-3.5 py-2.5 text-[13.5px] ${index === active ? 'bg-surface-3' : 'hover:bg-surface-3'}`}
                                // mousedown, not click: the field loses focus first and would close the list
                                onMouseDown={(e) => {
                                    e.preventDefault();
                                    onPick(match.id);
                                }}
                            >
                                <span className="min-w-0">
                                    <span className="font-bold">{match.question}</span>
                                    {match.phrase !== match.question && <span className="text-ink-2"> · {match.phrase}</span>}
                                </span>
                                <span className="tnum shrink-0 text-[12.5px] font-semibold text-ink-2">
                                    {t('faq.similar.score', { percent: Math.round(match.score * 100) })}
                                </span>
                            </li>
                        ))}
                    </ul>
                </div>
            )}
        </div>
    );
}
