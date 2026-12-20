import { Sparkles } from 'lucide-react';
import { useLayoutEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { HopplerLogo } from './HopplerLogo';
import { Panel } from './Panel';
import { useWidget, useWidgetState } from './WidgetContext';

export function App() {
    const { t } = useTranslation();
    const { store, shadowRoot } = useWidget();
    const open = useWidgetState(s => s.open);
    const launcher = useWidgetState(s => s.launcher);
    const launcherRef = useRef<HTMLButtonElement>(null);
    const returnFocusTo = useRef<HTMLElement | null>(null);
    const wasOpen = useRef(false);

    // A layout effect: it reads the focus before the panel takes it in its own effect.
    useLayoutEffect(() => {
        if (open && !wasOpen.current) {
            returnFocusTo.current = shadowRoot.activeElement as HTMLElement | null;
        }
        if (!open && wasOpen.current) {
            // Back to whatever opened the panel, normally the launcher.
            const target = returnFocusTo.current?.isConnected ? returnFocusTo.current : launcherRef.current;
            target?.focus();
        }
        wasOpen.current = open;
    }, [open, shadowRoot]);

    return (
        <>
            {launcher && !open && (
                <button
                    ref={launcherRef}
                    data-hoppler-launcher=""
                    type="button"
                    aria-label={t('launcher.label')}
                    onClick={() => store.getState().openPanel()}
                    className="fixed right-4 bottom-4 z-[2147483000] flex size-14 items-center justify-center rounded-full border border-border-soft bg-white text-primary shadow-card hover:bg-purple-50"
                >
                    <HopplerLogo size={32} />
                    <span
                        data-hoppler-ai-badge=""
                        className="absolute -top-1 -right-1 flex size-5 items-center justify-center rounded-full bg-primary text-primary-foreground"
                    >
                        <Sparkles aria-hidden="true" size={12} />
                    </span>
                </button>
            )}
            {open && <Panel />}
        </>
    );
}
