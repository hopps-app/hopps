import { ArrowUp } from 'lucide-react';
import { useEffect, useLayoutEffect, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { MAX_MESSAGE_CHARS } from '../chat/chatController';
import { useWidget, useWidgetState } from './WidgetContext';

const COUNTER_FROM = 1800;

/** The text field with the send button. Typing works while an answer streams, sending waits for it. */
export function Composer({ busy, inputRef }: { busy: boolean; inputRef: React.RefObject<HTMLTextAreaElement | null> }) {
    const { t } = useTranslation();
    const { store, controller } = useWidget();
    const draft = useWidgetState(s => s.draft);
    const freeAnswer = useWidgetState(s => s.freeAnswer);
    const mode = useWidgetState(s => s.mode);
    const composing = useRef(false);
    const [, setTick] = useState(0);

    // "Something else" was chosen: the person wants to type, so the cursor goes into the field.
    useEffect(() => {
        if (freeAnswer) {
            inputRef.current?.focus();
        }
    }, [freeAnswer, inputRef]);

    // Grows with the text up to 110 px; only then it scrolls.
    useLayoutEffect(() => {
        const field = inputRef.current;
        if (field) {
            field.style.height = '40px';
            field.style.height = `${Math.min(field.scrollHeight, 110)}px`;
            field.style.overflowY = field.scrollHeight > 110 ? 'auto' : 'hidden';
        }
    }, [draft, inputRef]);

    const submit = () => {
        if (!busy && draft.trim()) {
            controller.send(draft);
            setTick(tick => tick + 1);
        }
    };

    const onKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
        // Enter during an IME composition confirms the candidate, it does not send.
        if (event.key === 'Enter' && !event.shiftKey && !composing.current && !event.nativeEvent.isComposing) {
            event.preventDefault();
            submit();
        }
    };

    const left = MAX_MESSAGE_CHARS - draft.length;

    return (
        <div className="px-3.5 pt-3 pb-1.5">
            <div className="flex items-end gap-1 rounded-xl border border-line-2 bg-surface p-1 focus-within:border-pp focus-within:ring-3 focus-within:ring-pp-tint focus-within:shadow-[0_2px_8px_color-mix(in_srgb,var(--hpl-pp)_20%,transparent)]">
                <textarea
                    ref={inputRef}
                    value={draft}
                    rows={1}
                    maxLength={MAX_MESSAGE_CHARS}
                    aria-label={t('composer.label')}
                    placeholder={mode ? t(`composer.placeholderReport.${mode}`) : t('composer.placeholder')}
                    onChange={event => store.getState().setDraft(event.target.value)}
                    onKeyDown={onKeyDown}
                    onCompositionStart={() => (composing.current = true)}
                    onCompositionEnd={() => (composing.current = false)}
                    className="h-10 max-h-[110px] min-w-0 flex-1 resize-none border-0 bg-transparent px-3 py-[9px] text-[0.875rem] leading-[1.4] text-ink placeholder:text-ink-2 focus:outline-none"
                />
                {draft.trim() && (
                    <button
                        type="button"
                        aria-label={t('composer.send')}
                        disabled={busy}
                        onClick={submit}
                        className="mr-1 mb-1 grid size-8 flex-none max-md:size-10 cursor-pointer place-items-center rounded-lg border-0 bg-pp text-on-pp shadow-[0_1px_2px_rgba(120,60,180,0.25)] hover:bg-pp-deep focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50"
                    >
                        <ArrowUp aria-hidden="true" size={18} />
                    </button>
                )}
            </div>
            {draft.length >= COUNTER_FROM && (
                <p className="mt-1 text-right text-[0.75rem] text-ink-2" aria-live="polite">
                    {t('composer.remaining', { count: left })}
                </p>
            )}
        </div>
    );
}
