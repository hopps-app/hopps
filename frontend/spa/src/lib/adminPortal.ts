/** The realm role of platform administrators, the accounts that may use the admin portal. */
const ADMIN_ROLE = 'admin';

/**
 * Address of the admin portal, for the way back from support access (`VITE_ADMIN_URL`). Optional: without it the
 * app names the admin portal but cannot link to it. Trailing slashes are dropped.
 */
export function adminPortalUrl(): string | undefined {
    const configured = (import.meta.env.VITE_ADMIN_URL ?? '').trim();
    // Only a web address counts: an unset variable, or a placeholder the container did not replace, is none.
    if (!/^https?:\/\//i.test(configured)) return undefined;
    return configured.replace(/\/+$/, '');
}

/**
 * Whether the access token belongs to a platform administrator: its realm roles (`realm_access.roles`, as Keycloak
 * issues them and the backend reads them) contain `admin`. Only used to say the right thing to someone the backend
 * let in nowhere; what an account may do is always decided by the backend. Anything unreadable counts as no.
 */
export function isPlatformAdminToken(accessToken: string | undefined): boolean {
    const payload = accessToken?.split('.')[1];
    if (!payload) return false;
    try {
        const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
        const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
        const json = new TextDecoder().decode(Uint8Array.from(atob(padded), (c) => c.charCodeAt(0)));
        const roles: unknown = (JSON.parse(json) as { realm_access?: { roles?: unknown } }).realm_access?.roles;
        return Array.isArray(roles) && roles.includes(ADMIN_ROLE);
    } catch {
        return false;
    }
}
