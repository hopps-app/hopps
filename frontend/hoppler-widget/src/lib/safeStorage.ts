/**
 * Browser storage that never throws: private mode, blocked cookies and sandboxed frames make `sessionStorage` and
 * `localStorage` throw on access. The widget then simply forgets, it never breaks the host page.
 */
export interface SafeStorage {
    get(key: string): string | null;
    set(key: string, value: string): void;
    remove(key: string): void;
}

export function safeStorage(kind: 'session' | 'local'): SafeStorage {
    const storage = (): Storage | undefined => {
        try {
            return kind === 'session' ? window.sessionStorage : window.localStorage;
        } catch {
            return undefined;
        }
    };
    return {
        get(key) {
            try {
                return storage()?.getItem(key) ?? null;
            } catch {
                return null;
            }
        },
        set(key, value) {
            try {
                storage()?.setItem(key, value);
            } catch {
                // storage full or blocked
            }
        },
        remove(key) {
            try {
                storage()?.removeItem(key);
            } catch {
                // storage blocked
            }
        },
    };
}
