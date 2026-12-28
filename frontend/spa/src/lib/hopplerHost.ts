import type { HopplerWidgetElement } from '@hopps/hoppler-widget';
import { useSyncExternalStore } from 'react';

import { hopplerUrl } from '@/lib/hopplerUrl';

let widget: HopplerWidgetElement | null = null;
let stopListening: (() => void) | null = null;
const listeners = new Set<() => void>();

const notify = () => listeners.forEach((listener) => listener());

/** Called by the mount when the widget is on the page and when it is gone again. */
export function registerHopplerWidget(element: HopplerWidgetElement | null) {
    stopListening?.();
    stopListening = null;
    widget = element;
    if (element) {
        // The widget tells when the chatbot service stops answering and when it is back.
        element.addEventListener('hoppler-availability', notify);
        stopListening = () => element.removeEventListener('hoppler-availability', notify);
    }
    notify();
}

/** Opens the panel of the widget, if it is on the page. */
export function openHoppler() {
    widget?.open({ starters: false });
}

/** Whether the widget is on the page and the service answers, so a button that opens it only shows up when there is something to open. */
export function useHopplerAvailable(): boolean {
    return useSyncExternalStore(
        (listener) => {
            listeners.add(listener);
            return () => listeners.delete(listener);
        },
        () => widget !== null && widget.available
    );
}

/** Whether the assistant is set up for this instance at all. */
export function hopplerConfigured(): boolean {
    return !!hopplerUrl();
}

let reportDrawerOpen = false;
const drawerListeners = new Set<() => void>();

/** Opens the drawer with the plain report form, e.g. when Hoppler cannot answer. */
export function openReportDrawer() {
    reportDrawerOpen = true;
    drawerListeners.forEach((listener) => listener());
}

export function closeReportDrawer() {
    reportDrawerOpen = false;
    drawerListeners.forEach((listener) => listener());
}

export function useReportDrawerOpen(): boolean {
    return useSyncExternalStore(
        (listener) => {
            drawerListeners.add(listener);
            return () => drawerListeners.delete(listener);
        },
        () => reportDrawerOpen
    );
}
