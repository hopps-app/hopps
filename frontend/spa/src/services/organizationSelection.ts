const STORAGE_KEY = 'hopps.organization';

/**
 * The organization this tab acts in, as its slug. The api-client puts it into the path of every request
 * (`/v/{slug}/…`); without one the backend picks the last selected organization, else the oldest membership.
 *
 * Kept per tab in sessionStorage: a switch in one tab must not redirect the requests of another tab that still shows
 * the previous organization's data. A reload keeps the tab's organization; a new tab starts without a slug and gets the
 * last selection saved on the server.
 */
export const organizationSelection = {
    get(): string | undefined {
        try {
            return sessionStorage.getItem(STORAGE_KEY) || undefined;
        } catch {
            // Storage can be unavailable (privacy mode, blocked cookies): then the backend's choice applies.
            return undefined;
        }
    },
    set(slug: string): void {
        try {
            sessionStorage.setItem(STORAGE_KEY, slug);
        } catch (e) {
            console.warn('Could not store the selected organization:', e);
        }
    },
    clear(): void {
        try {
            sessionStorage.removeItem(STORAGE_KEY);
        } catch {
            // Nothing stored that could be removed.
        }
    },
};

export default organizationSelection;
