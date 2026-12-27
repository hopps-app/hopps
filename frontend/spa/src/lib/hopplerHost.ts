import type { HopplerWidgetElement } from '@hopps/hoppler-widget';
import { useSyncExternalStore } from 'react';

let widget: HopplerWidgetElement | null = null;
const listeners = new Set<() => void>();

/** Called by the mount when the widget is on the page and when it is gone again. */
export function registerHopplerWidget(element: HopplerWidgetElement | null) {
    widget = element;
    listeners.forEach((listener) => listener());
}

/** Opens the panel of the widget, if it is on the page. */
export function openHoppler() {
    widget?.open({ starters: false });
}

/** Whether the widget is on the page, so a button that opens it only shows up when there is something to open. */
export function useHopplerAvailable(): boolean {
    return useSyncExternalStore(
        (listener) => {
            listeners.add(listener);
            return () => listeners.delete(listener);
        },
        () => widget !== null
    );
}
