import { apiClient } from '@/services/apiClient';

/**
 * Where the member-facing SPA lives; the same setting impersonation uses, with the same fallback to the dev port.
 */
const SPA_URL = (import.meta.env.VITE_SPA_URL ?? 'http://localhost:5173').replace(/\/+$/, '');

/** The address at which the member app opens the organization: its entry link `/v/{slug}`. */
export function organizationEntryLink(slug: string): string {
    return `${SPA_URL}/v/${encodeURIComponent(slug)}`;
}

/**
 * Opens an organization in the member app, in a new tab, for support access: the administrator works there under
 * their own login with all of the owner's rights. Unlike impersonation, nothing happens to the login of this tab.
 *
 * The backend records the opening and answers with the slug. Browsers only allow a new tab as the direct result of a
 * click, so the tab is opened right away, empty, and sent to the organization once the answer is there; if the
 * backend refuses, it is closed again. A browser that blocks the tab altogether gets the organization in this tab.
 *
 * @throws whatever the request throws, for the caller to tell the administrator
 */
export async function openOrganization(organizationId: number): Promise<void> {
    const tab = window.open('', '_blank');
    try {
        const ticket = await apiClient.openOrganizationAsSupport(organizationId);
        if (!ticket.slug) throw new Error('The backend named no organization');
        const url = organizationEntryLink(ticket.slug);
        if (tab) {
            // The new tab must not be able to reach back into the admin portal.
            tab.opener = null;
            tab.location.replace(url);
        } else {
            window.location.assign(url);
        }
    } catch (e) {
        tab?.close();
        throw e;
    }
}
