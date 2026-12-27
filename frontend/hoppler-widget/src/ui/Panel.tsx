import { RotateCcw, X } from 'lucide-react';
import { useEffect, useRef, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useIsPhone } from '../hooks/useMediaQuery';
import { Avatar } from './Avatar';
import { Composer } from './Composer';
import { MessageList } from './MessageList';
import { useWidget, useWidgetState } from './WidgetContext';

const FOCUSABLE = 'button:not([disabled]), [href], input, textarea, select, [tabindex]:not([tabindex="-1"])';

/**
 * The chat panel. A small window next to the launcher on desktop, which does not trap focus; a full screen dialog
 * below 768 px, which does.
 */
export function Panel() {
    const { t } = useTranslation();
    const { store, controller, shadowRoot } = useWidget();
    const phone = useIsPhone();
    const privacyUrl = useWidgetState(s => s.privacyUrl);
    const busy = useWidgetState(s => s.blocks.some(block => block.kind === 'answer' && block.status === 'streaming'));
    // While a question with options is open, the options are the way to answer; "something else" brings the field back.
    const choicesOpen = useWidgetState(s => {
        const last = s.blocks[s.blocks.length - 1];
        return last?.kind === 'answer' && last.status === 'done' && !!last.answer?.choices?.length;
    });
    const freeAnswer = useWidgetState(s => s.freeAnswer);
    const panelRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLTextAreaElement>(null);

    useEffect(() => {
        void controller.loadContext();
        // On a touch screen the keyboard would cover the greeting, so the panel itself takes the focus there.
        (phone ? panelRef.current : inputRef.current)?.focus();
        // Only once, when the panel opens.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        if (event.key === 'Escape') {
            // Only closes when the focus is inside; the host page never sees the key (the SPA's tree view listens on window).
            event.stopPropagation();
            store.getState().closePanel();
            return;
        }
        if (event.key !== 'Tab' || !phone) {
            return;
        }
        const focusable = Array.from(panelRef.current?.querySelectorAll<HTMLElement>(FOCUSABLE) ?? []);
        if (focusable.length === 0) {
            event.preventDefault();
            return;
        }
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        const active = shadowRoot.activeElement;
        if (event.shiftKey && (active === first || active === panelRef.current)) {
            event.preventDefault();
            last.focus();
        } else if (!event.shiftKey && active === last) {
            event.preventDefault();
            first.focus();
        }
    };

    return (
        <div
            ref={panelRef}
            role="dialog"
            aria-modal={phone ? true : undefined}
            aria-label={t('panel.label')}
            tabIndex={-1}
            onKeyDown={onKeyDown}
            className={`hpl-pop fixed flex flex-col overflow-hidden bg-surface text-ink outline-none ${
                phone
                    ? 'inset-0 z-(--hpl-z-full) h-dvh'
                    : 'hpl-scale right-[calc(24px+env(safe-area-inset-right))] bottom-[calc(24px+env(safe-area-inset-bottom))] z-(--hpl-z) h-[min(580px,calc(100dvh-48px))] w-[360px] max-w-[calc(100vw-32px)] rounded-[18px] border border-line shadow-widget-lg'
            }`}
        >
            <header className="flex items-center gap-[11px] py-3.5 pr-3.5 pl-4">
                <Avatar size="large" />
                <div className="min-w-0 flex-1">
                    <h2 className="m-0 text-base leading-tight font-extrabold tracking-[-0.02em]">{t('panel.title')}</h2>
                    <p className="m-0 text-[12.5px] text-ink-2">{t('panel.subtitle')}</p>
                </div>
                <HeaderButton label={t('panel.reset')} onClick={() => controller.reset()}>
                    <RotateCcw aria-hidden="true" size={18} />
                </HeaderButton>
                <HeaderButton label={t('launcher.close')} onClick={() => store.getState().closePanel()}>
                    <X aria-hidden="true" size={18} />
                </HeaderButton>
            </header>

            <MessageList />
            {(!choicesOpen || freeAnswer) && <Composer busy={busy} inputRef={inputRef} />}

            <footer className="px-3.5 pb-2.5 text-center text-[11.5px] leading-[1.4] text-ink-2">
                {t('panel.disclaimer')}{' '}
                <a href={privacyUrl} target="_blank" rel="noopener noreferrer" className="underline">
                    {t('panel.privacy')}
                </a>
            </footer>
        </div>
    );
}

function HeaderButton({ label, onClick, children }: { label: string; onClick: () => void; children: React.ReactNode }) {
    return (
        <button
            type="button"
            aria-label={label}
            title={label}
            onClick={onClick}
            className="grid size-10 cursor-pointer place-items-center rounded-[10px] border-0 bg-transparent text-ink-2 hover:bg-surface-3 hover:text-ink focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none md:size-[34px]"
        >
            {children}
        </button>
    );
}
