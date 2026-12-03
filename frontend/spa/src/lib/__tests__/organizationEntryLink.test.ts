import { afterEach, describe, expect, it, vi } from 'vitest';

import { consumeOrganizationEntryLink } from '@/lib/organizationEntryLink';
import { organizationSelection } from '@/services/organizationSelection';

function at(pathname: string, search = '', hash = '') {
    return { pathname, search, hash };
}

describe('consumeOrganizationEntryLink', () => {
    afterEach(() => {
        sessionStorage.clear();
    });

    it('pins the organization of /v/{slug} and continues on the dashboard', () => {
        const history = { replaceState: vi.fn() };

        expect(consumeOrganizationEntryLink(at('/v/buehnefrei-ev'), history)).toBe('buehnefrei-ev');

        expect(organizationSelection.get()).toBe('buehnefrei-ev');
        expect(history.replaceState).toHaveBeenCalledWith(null, '', '/dashboard');
    });

    it('treats a trailing slash like no page', () => {
        const history = { replaceState: vi.fn() };

        consumeOrganizationEntryLink(at('/v/buehnefrei-ev/'), history);

        expect(history.replaceState).toHaveBeenCalledWith(null, '', '/dashboard');
    });

    it('continues on the page behind the slug and keeps query and hash', () => {
        const history = { replaceState: vi.fn() };

        expect(consumeOrganizationEntryLink(at('/v/gruenes-herz-ev/receipts', '?id=7', '#top'), history)).toBe('gruenes-herz-ev');

        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
        expect(history.replaceState).toHaveBeenCalledWith(null, '', '/receipts?id=7#top');
    });

    it('replaces the organization an earlier visit pinned in this tab', () => {
        organizationSelection.set('gruenes-herz-ev');

        consumeOrganizationEntryLink(at('/v/buehnefrei-ev'), { replaceState: vi.fn() });

        expect(organizationSelection.get()).toBe('buehnefrei-ev');
    });

    it.each(['/', '/dashboard', '/verband/landesverband', '/v', '/v/', '/vorlagen/x'])('leaves %s alone', (pathname) => {
        const history = { replaceState: vi.fn() };
        organizationSelection.set('gruenes-herz-ev');

        expect(consumeOrganizationEntryLink(at(pathname), history)).toBeUndefined();

        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
        expect(history.replaceState).not.toHaveBeenCalled();
    });

    it('leaves an address alone whose slug cannot be decoded', () => {
        const history = { replaceState: vi.fn() };

        expect(consumeOrganizationEntryLink(at('/v/%E0%A4%A'), history)).toBeUndefined();

        expect(organizationSelection.get()).toBeUndefined();
        expect(history.replaceState).not.toHaveBeenCalled();
    });
});
