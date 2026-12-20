import { X } from 'lucide-react';
import { useEffect, useRef, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { HopplerLogo } from './HopplerLogo';
import { useWidget, useWidgetState } from './WidgetContext';

const FOCUSABLE = 'button, [href], input, textarea, select, [tabindex]:not([tabindex="-1"])';

/** The chat panel. The conversation itself follows with the answer feature; for now it holds the frame. */
export function Panel() {
    const { t } = useTranslation();
    const { store } = useWidget();
    const mode = useWidgetState(s => s.mode);
    const panelRef = useRef<HTMLDivElement>(null);

    useEffect(() => {
        panelRef.current?.focus();
    }, []);

    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        if (event.key === 'Escape') {
            event.stopPropagation();
            store.getState().closePanel();
            return;
        }
        if (event.key !== 'Tab') {
            return;
        }
        // Keep the focus inside the open panel.
        const focusable = Array.from(panelRef.current?.querySelectorAll<HTMLElement>(FOCUSABLE) ?? []);
        if (focusable.length === 0) {
            event.preventDefault();
            return;
        }
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        const active = panelRef.current?.getRootNode() instanceof ShadowRoot ? (panelRef.current.getRootNode() as ShadowRoot).activeElement : document.activeElement;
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
            aria-label={t('panel.title')}
            tabIndex={-1}
            onKeyDown={onKeyDown}
            className="fixed inset-0 z-[2147483000] flex flex-col bg-white text-foreground shadow-card outline-none md:inset-auto md:right-4 md:bottom-4 md:h-[600px] md:max-h-[calc(100vh-2rem)] md:w-[400px] md:rounded-xl md:border md:border-border-soft"
        >
            <header className="flex items-center justify-between gap-2 border-b border-border-soft px-4 py-3">
                <div className="flex items-center gap-3">
                    <HopplerLogo size={28} className="shrink-0 text-primary" />
                    <div>
                        <h2 className="text-base font-semibold">{t('panel.title')}</h2>
                        <p className="text-xs text-muted-foreground">{mode ? t(`mode.${mode}`) : t('panel.subtitle')}</p>
                    </div>
                </div>
                <button type="button" aria-label={t('panel.close')} onClick={() => store.getState().closePanel()} className="rounded-md p-1 hover:bg-purple-50">
                    <X aria-hidden="true" size={20} />
                </button>
            </header>
            <div role="log" aria-live="polite" aria-label={t('messages.label')} className="flex-1 overflow-y-auto p-4 text-sm text-muted-foreground">
                {t('panel.placeholder')}
            </div>
        </div>
    );
}
