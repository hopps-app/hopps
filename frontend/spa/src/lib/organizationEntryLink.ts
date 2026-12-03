import { organizationSelection } from '@/services/organizationSelection';

/** `/v/{slug}` or `/v/{slug}/page`: the same prefix the API uses to name the organization of a request. */
const ENTRY_LINK = /^\/v\/([^/]+)(\/.*)?$/;

/** Where an entry link without a page leads. */
const DEFAULT_PAGE = '/dashboard';

/**
 * Takes an entry link `/v/{slug}[/page]` off the address: the organization is pinned for this tab
 * ({@link organizationSelection}), and the address becomes the page (the dashboard without one), keeping query and
 * hash. Any other address is left alone.
 *
 * The admin portal opens an organization this way. It works for anyone: whether the person may act in the
 * organization is decided by the backend, and an organization they cannot reach is dropped again when the app loads
 * (see App.tsx).
 *
 * Call it before the login is checked: the address then already is the page a login returns to, and the pinned slug
 * survives the redirect to the identity provider.
 *
 * @returns the slug of the entry link, or undefined if the address is none
 */
export function consumeOrganizationEntryLink(
    location: Pick<Location, 'pathname' | 'search' | 'hash'> = window.location,
    history: Pick<History, 'replaceState'> = window.history
): string | undefined {
    const match = ENTRY_LINK.exec(location.pathname);
    if (!match) return undefined;

    let slug: string;
    try {
        slug = decodeURIComponent(match[1]);
    } catch {
        // Not a slug anyone could have: leave the address to the router's not-found page.
        return undefined;
    }
    const page = match[2] && match[2] !== '/' ? match[2] : DEFAULT_PAGE;

    organizationSelection.set(slug);
    history.replaceState(null, '', `${page}${location.search}${location.hash}`);
    return slug;
}
