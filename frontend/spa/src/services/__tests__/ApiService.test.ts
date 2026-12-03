import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import apiService from '../ApiService';
import { organizationSelection } from '../organizationSelection';

vi.mock('@/services/auth/auth.service.ts', () => ({
    default: {
        getAuthToken: () => 'token',
        refreshToken: () => Promise.resolve(false),
    },
}));

const baseUrl = String(import.meta.env.VITE_API_ORG_URL).replace(/\/+$/, '');

describe('ApiService', () => {
    const fetchMock = vi.fn();

    beforeEach(() => {
        fetchMock.mockResolvedValue(
            new Response(JSON.stringify({ name: 'Theatervereine Bühnefrei e.V.', slug: 'buehnefrei-ev' }), {
                status: 200,
                headers: { 'Content-Type': 'application/json' },
            })
        );
        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        fetchMock.mockReset();
        sessionStorage.clear();
    });

    function requestedUrl(): string {
        expect(fetchMock).toHaveBeenCalledTimes(1);
        return String(fetchMock.mock.calls[0][0]);
    }

    function requestedHeaders(): Record<string, string> {
        return (fetchMock.mock.calls[0][1] as RequestInit).headers as Record<string, string>;
    }

    it('names the selected organization in the path prefix', async () => {
        organizationSelection.set('buehnefrei-ev');

        await apiService.orgService.myGET();

        expect(requestedUrl()).toBe(`${baseUrl}/v/buehnefrei-ev/organization/my`);
        expect(Object.keys(requestedHeaders())).not.toContain('X-Hopps-Organization');
    });

    it('leaves the url alone without a selection', async () => {
        await apiService.orgService.myGET();

        expect(requestedUrl()).toBe(`${baseUrl}/organization/my`);
        expect(Object.keys(requestedHeaders())).not.toContain('X-Hopps-Organization');
    });

    it('reads the selection per request', async () => {
        organizationSelection.set('gruenes-herz-ev');
        await apiService.orgService.myGET();
        expect(requestedUrl()).toBe(`${baseUrl}/v/gruenes-herz-ev/organization/my`);
    });
});
