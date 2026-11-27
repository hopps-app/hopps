const STORAGE_KEY = 'hopps.organization';

/**
 * The organization this browser acts in, as its slug. The api-client sends it with every request as
 * `X-Hopps-Organization`; without one the backend picks the last selected organization, else the oldest membership.
 * Kept in localStorage so a reload, a new tab and the next login stay in the same organization.
 */
export const organizationSelection = {
    get(): string | undefined {
        try {
            return localStorage.getItem(STORAGE_KEY) || undefined;
        } catch {
            // Storage can be unavailable (privacy mode, blocked cookies): then the backend's choice applies.
            return undefined;
        }
    },
    set(slug: string): void {
        try {
            localStorage.setItem(STORAGE_KEY, slug);
        } catch (e) {
            console.warn('Could not store the selected organization:', e);
        }
    },
    clear(): void {
        try {
            localStorage.removeItem(STORAGE_KEY);
        } catch {
            // Nothing stored that could be removed.
        }
    },
};

export default organizationSelection;
