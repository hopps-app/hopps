import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { safeStorage } from '../lib/safeStorage';
import { isAvailable } from '../store/widgetStore';
import { Launcher } from './Launcher';
import { Panel } from './Panel';
import { Teaser } from './Teaser';
import { useWidget, useWidgetState } from './WidgetContext';

const TEASER_KEY = 'hoppler:teaser-dismissed';
const TEASER_DELAY = 1800;

export function App() {
    const { store, shadowRoot } = useWidget();
    const open = useWidgetState(s => s.open);
    // The button stays away while the service cannot be reached: there is nobody to ask.
    const launcher = useWidgetState(s => s.launcher && isAvailable(s));
    const launcherRef = useRef<HTMLButtonElement>(null);
    const returnFocusTo = useRef<HTMLElement | null>(null);
    const wasOpen = useRef(false);
    const local = useRef(safeStorage('local'));
    const [teaser, setTeaser] = useState(false);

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

    // The teaser ends the first time the panel opens.
    useEffect(() => {
        if (open) {
            local.current.set(TEASER_KEY, '1');
            setTeaser(false);
        }
    }, [open]);

    // The teaser comes once per browser, shortly after load.
    useEffect(() => {
        if (!launcher || local.current.get(TEASER_KEY) === '1') {
            return;
        }
        const timer = setTimeout(() => setTeaser(true), TEASER_DELAY);
        return () => clearTimeout(timer);
    }, [launcher]);

    const dismissTeaser = () => {
        local.current.set(TEASER_KEY, '1');
        setTeaser(false);
    };

    return (
        <>
            {launcher && <Launcher ref={launcherRef} />}
            {launcher && teaser && !open && (
                <Teaser
                    onDismiss={dismissTeaser}
                    onOpen={() => {
                        dismissTeaser();
                        store.getState().openPanel();
                    }}
                />
            )}
            {open && <Panel />}
        </>
    );
}
