import { afterEach, describe, expect, it, vi } from 'vitest';

import { adminPortalUrl, isPlatformAdminToken } from '@/lib/adminPortal';

/** A token as an identity provider issues it, as far as it matters here: header.payload.signature, base64url. */
function token(payload: unknown): string {
    const encode = (value: unknown) => btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
    return `${encode({ alg: 'none' })}.${encode(payload)}.signature`;
}

describe('isPlatformAdminToken', () => {
    it('recognises the realm role admin', () => {
        expect(isPlatformAdminToken(token({ realm_access: { roles: ['user', 'admin'] } }))).toBe(true);
    });

    it('reads payloads with characters outside ASCII', () => {
        expect(isPlatformAdminToken(token({ name: 'Jose', org: 'Buehne ~~~ ???', realm_access: { roles: ['admin'] } }))).toBe(true);
    });

    it.each([
        ['other roles', token({ realm_access: { roles: ['user', 'org-admin'] } })],
        ['no roles', token({ sub: 'x' })],
        ['roles that are no list', token({ realm_access: { roles: 'admin' } })],
        ['a client role of the same name', token({ resource_access: { hopps: { roles: ['admin'] } } })],
        ['no token', undefined],
        ['something that is no token', 'not-a-token'],
        ['an unreadable payload', 'a.%%%.c'],
    ])('says no for %s', (_name, accessToken) => {
        expect(isPlatformAdminToken(accessToken)).toBe(false);
    });
});

describe('adminPortalUrl', () => {
    afterEach(() => {
        vi.unstubAllEnvs();
    });

    it('is the configured address without trailing slashes', () => {
        vi.stubEnv('VITE_ADMIN_URL', ' https://admin.example.test/ ');
        expect(adminPortalUrl()).toBe('https://admin.example.test');
    });

    it.each(['', '   ', 'VITE_ADMIN_URL_VALUE', 'javascript:alert(1)', '/admin'])('is unset for "%s"', (value) => {
        vi.stubEnv('VITE_ADMIN_URL', value);
        expect(adminPortalUrl()).toBeUndefined();
    });
});
