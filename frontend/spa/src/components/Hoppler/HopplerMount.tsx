import type { HopplerWidgetElement } from '@hopps/hoppler-widget';
import { useEffect, useRef } from 'react';

import i18n from '@/i18n';
import { CreateReportDrawer } from '@/components/MyReports/CreateReportDrawer';
import { openReportDrawer, registerHopplerWidget } from '@/lib/hopplerHost';
import { useHopplerEnabled } from '@/lib/hopplerPreference';
import { hopplerUrl } from '@/lib/hopplerUrl';
import { useStore } from '@/store/store';
import authService from '@/services/auth/auth.service';

interface HopplerMountProps {
    /** Told when the widget is on the page (with its launcher in the corner) and when it is gone again. */
    onActiveChange?: (active: boolean) => void;
}

/**
 * Puts the Hoppler assistant on the page. Renders nothing when `VITE_HOPPLER_URL` is not set, and nothing when the
 * widget cannot be loaded: the app works the same without it. Whoever switched Hoppler off in the settings gets no
 * widget; the report form of the app stays.
 */
export function HopplerMount({ onActiveChange }: HopplerMountProps) {
    const configured = hopplerUrl();
    // Off when the organization switched the assistant off, or when the person did in their own settings.
    const organizationEnabled = useStore((state) => state.organization?.hopplerEnabled !== false);
    const personEnabled = useHopplerEnabled();
    const enabled = organizationEnabled && personEnabled;
    const url = enabled ? configured : undefined;
    const host = useRef<HTMLDivElement>(null);
    const notify = useRef(onActiveChange);
    useEffect(() => {
        notify.current = onActiveChange;
    });

    useEffect(() => {
        if (!url || !host.current) {
            return;
        }
        const container = host.current;
        let widget: HopplerWidgetElement | undefined;
        let stopped = false;
        const cleanups: Array<() => void> = [];

        // The widget is its own chunk: people without the feature never download it.
        import('@hopps/hoppler-widget')
            .then(() => {
                if (stopped) {
                    return;
                }
                const element = document.createElement('hoppler-widget') as HopplerWidgetElement;
                element.setAttribute('channel', 'app');
                element.setAttribute('api-url', url);
                element.setAttribute('lang', widgetLanguage());
                element.setAttribute('theme', widgetTheme());

                element.configure({
                    getToken: async () => {
                        if (!authService.isAuthenticated()) {
                            await authService.refreshToken();
                        }
                        return authService.getAuthToken();
                    },
                    // Only the path, never the query string.
                    getRoute: () => location.pathname,
                    clientMeta: () => ({
                        route: location.pathname,
                        viewport: `${window.innerWidth}x${window.innerHeight}`,
                        userAgent: navigator.userAgent,
                    }),
                });

                const onLanguage = () => element.setAttribute('lang', widgetLanguage());
                i18n.on('languageChanged', onLanguage);
                cleanups.push(() => i18n.off('languageChanged', onLanguage));

                // ThemeService has no change event, so the class on <html> is watched.
                const observer = new MutationObserver(() => element.setAttribute('theme', widgetTheme()));
                observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] });
                cleanups.push(() => observer.disconnect());

                // When the chat cannot answer, the app's own report drawer takes over from the form in the chat.
                const onFallback = (event: Event) => {
                    event.preventDefault();
                    openReportDrawer();
                };
                element.addEventListener('hoppler-fallback', onFallback);
                cleanups.push(() => element.removeEventListener('hoppler-fallback', onFallback));

                container.appendChild(element);
                widget = element;
                registerHopplerWidget(element);
                notify.current?.(true);
            })
            .catch((error) => {
                console.warn('Hoppler widget not loaded:', error);
            });

        return () => {
            stopped = true;
            cleanups.forEach((cleanup) => cleanup());
            if (widget) {
                // Logout or leaving the authenticated area: the next person starts a new conversation.
                widget.reset();
                widget.remove();
                registerHopplerWidget(null);
                notify.current?.(false);
            }
        };
    }, [url]);

    if (!configured) {
        return null;
    }
    return (
        <>
            <div ref={host} data-testid="hoppler-mount" />
            <CreateReportDrawer />
        </>
    );
}

/** German for German, English for every other language of the app. */
function widgetLanguage(): 'de' | 'en' {
    return i18n.language?.toLowerCase().startsWith('de') ? 'de' : 'en';
}

function widgetTheme(): 'light' | 'dark' {
    return document.documentElement.classList.contains('dark') ? 'dark' : 'light';
}
