import { useSyncExternalStore } from 'react';

const KEY = 'HOPPLER_ENABLED';
const CHANGED = 'hoppler-preference-changed';

/** Whether this person wants the Hoppler assistant on the page. On unless they switched it off in this browser. */
export function isHopplerEnabled(): boolean {
    try {
        return localStorage.getItem(KEY) !== 'false';
    } catch {
        return true;
    }
}

export function setHopplerEnabled(enabled: boolean) {
    try {
        if (enabled) {
            localStorage.removeItem(KEY);
        } else {
            localStorage.setItem(KEY, 'false');
        }
    } catch {
        // Storage is not available: the choice only lasts until the page is closed
    }
    window.dispatchEvent(new Event(CHANGED));
}

function subscribe(listener: () => void) {
    window.addEventListener(CHANGED, listener);
    // Another tab of the same browser changed it
    window.addEventListener('storage', listener);
    return () => {
        window.removeEventListener(CHANGED, listener);
        window.removeEventListener('storage', listener);
    };
}

export function useHopplerEnabled(): boolean {
    return useSyncExternalStore(subscribe, isHopplerEnabled);
}
