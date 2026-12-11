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
 * @throws whatever the request throws, for the caller to tell the administrator
 */
export async function openOrganization(organizationId: number): Promise<void> {
    await openInMemberApp(async () => {
        const ticket = await apiClient.openOrganizationAsSupport(organizationId);
        if (!ticket.slug) throw new Error('The backend named no organization');
        return organizationEntryLink(ticket.slug);
    });
}

/** The address at which the member app opens an association: its overview `/verband/{slug}`. */
export function verbandEntryLink(slug: string): string {
    return `${SPA_URL}/verband/${encodeURIComponent(slug)}`;
}

/**
 * Opens an association in the member app, in a new tab, for support access: the administrator manages it there under
 * their own login like its managers, without being appointed.
 *
 * @throws whatever the request throws, for the caller to tell the administrator
 */
export async function openVerband(slug: string): Promise<void> {
    await openInMemberApp(async () => {
        const ticket = await apiClient.openVerbandAsSupport(slug);
        if (!ticket.slug) throw new Error('The backend named no association');
        return verbandEntryLink(ticket.slug);
    });
}

/**
 * Opens the address the backend's answer leads to in a new tab. The backend records the opening first. Browsers only
 * allow a new tab as the direct result of a click, so the tab is opened right away, empty, and sent on once the answer
 * is there; if the backend refuses, it is closed again. A browser that blocks the tab altogether gets the page in this
 * tab.
 */
async function openInMemberApp(record: () => Promise<string>): Promise<void> {
    const tab = window.open('', '_blank');
    try {
        const url = await record();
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
