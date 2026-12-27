import { renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { documentSocketProtocols, documentSocketUrl, useDocumentEvents } from '../useDocumentEvents';

import authService from '@/services/auth/auth.service';
import { organizationSelection } from '@/services/organizationSelection';

vi.mock('@/services/auth/auth.service', () => ({
    default: { getAuthToken: vi.fn() },
}));

const PAGE = { protocol: 'https:', host: 'app.hopps.cloud' };

describe('documentSocketUrl', () => {
    it('puts the organization prefix behind an absolute API base', () => {
        expect(documentSocketUrl('https://api.hopps.cloud/', PAGE, 'buehnefrei-ev')).toBe('wss://api.hopps.cloud/v/buehnefrei-ev/ws/documents');
        expect(documentSocketUrl('http://localhost:8101', PAGE, 'buehnefrei-ev')).toBe('ws://localhost:8101/v/buehnefrei-ev/ws/documents');
    });

    it('connects without prefix when no organization is selected', () => {
        expect(documentSocketUrl('https://api.hopps.cloud', PAGE, undefined)).toBe('wss://api.hopps.cloud/ws/documents');
    });

    it('uses the page origin for a relative API base', () => {
        expect(documentSocketUrl('/api', PAGE, 'grünes herz')).toBe('wss://app.hopps.cloud/v/gr%C3%BCnes%20herz/ws/documents');
        expect(documentSocketUrl(undefined, { protocol: 'http:', host: 'localhost:5173' }, undefined)).toBe('ws://localhost:5173/ws/documents');
    });
});

describe('documentSocketProtocols', () => {
    it('carries the token in a subprotocol a browser accepts', () => {
        const protocols = documentSocketProtocols('eyJhbGciOi.payload.sig-_');
        expect(protocols).toEqual(['bearer-token-carrier', 'quarkus-http-upgrade#Authorization#Bearer%20eyJhbGciOi.payload.sig-_']);
        // A subprotocol is an RFC 6455 token: no spaces or separators such as "/", "=" or ",".
        protocols.forEach((protocol) => expect(protocol).toMatch(/^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/));
    });
});

describe('useDocumentEvents', () => {
    const sockets: { url: string; protocols: string[] }[] = [];

    beforeEach(() => {
        sockets.length = 0;
        vi.stubGlobal(
            'WebSocket',
            class {
                onmessage: unknown;
                onclose: unknown;
                onerror: unknown;
                constructor(url: string, protocols: string[]) {
                    sockets.push({ url, protocols });
                }
                close() {}
            }
        );
        vi.stubEnv('VITE_API_ORG_URL', 'https://api.hopps.cloud');
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.unstubAllEnvs();
        vi.clearAllMocks();
        organizationSelection.clear();
    });

    it('connects to the selected organization with the current token', () => {
        organizationSelection.set('buehnefrei-ev');
        vi.mocked(authService.getAuthToken).mockReturnValue('token-1');

        const { unmount } = renderHook(() => useDocumentEvents(() => {}));

        expect(sockets).toEqual([
            {
                url: 'wss://api.hopps.cloud/v/buehnefrei-ev/ws/documents',
                protocols: ['bearer-token-carrier', 'quarkus-http-upgrade#Authorization#Bearer%20token-1'],
            },
        ]);
        unmount();
    });

    it('does not connect without a token', () => {
        vi.mocked(authService.getAuthToken).mockReturnValue(undefined);

        const { unmount } = renderHook(() => useDocumentEvents(() => {}));

        expect(sockets).toEqual([]);
        unmount();
    });
});
