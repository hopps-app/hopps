import { ApiException, type Organization, type User } from '@hopps/api-client';
import { render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import App from '../App';

import apiService from '@/services/ApiService';
import authService from '@/services/auth/auth.service.ts';
import { fetchInstanceInfo } from '@/services/instance/instanceService';
import { organizationSelection } from '@/services/organizationSelection';
import { useStore } from '@/store/store';

vi.mock('../AppRoutes', () => ({ default: () => <div data-testid="routes" /> }));
vi.mock('@/services/ThemeService.ts', () => ({ default: { init: vi.fn() } }));
vi.mock('@/services/LanguageService.ts', () => ({ default: { init: vi.fn() } }));
vi.mock('@/services/EmojiService', () => ({ default: { init: vi.fn().mockResolvedValue(undefined) } }));
vi.mock('@/services/ConnectivityService.ts', async () => {
    const { useStore } = await import('@/store/store');
    return {
        default: {
            checkAll: vi.fn(async () => {
                useStore.setState({ identityProviderReachable: true, backendReachable: true });
            }),
        },
    };
});
vi.mock('@/services/instance/instanceService', () => ({
    fetchInstanceInfo: vi.fn().mockResolvedValue({ tenancy: 'multi', setupRequired: false }),
}));

vi.mock('@/services/auth/auth.service.ts', () => ({
    default: {
        init: vi.fn().mockResolvedValue(true),
        isAuthenticated: vi.fn().mockReturnValue(true),
        getAuthToken: vi.fn(),
    },
}));
vi.mock('@/services/ApiService', () => ({ default: { orgService: { myGET: vi.fn(), getMyVerbaende: vi.fn() } } }));

function forbidden(code: string) {
    return new ApiException('Forbidden', 403, JSON.stringify({ code, message: 'no access' }), {}, null);
}

const FALLBACK = { id: 2, slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.' } as Organization;

describe('App – loading the organization', () => {
    beforeEach(() => {
        vi.mocked(apiService.orgService.myGET).mockReset();
        vi.mocked(apiService.orgService.getMyVerbaende).mockReset().mockResolvedValue([]);
        vi.spyOn(console, 'error').mockImplementation(() => {});
        useStore.setState({
            isInitialized: false,
            isAuthenticated: true,
            user: { id: 'alice', name: 'Alice', email: 'alice@example.test' } as unknown as User,
            organization: null,
            organizationError: false,
            associationHome: null,
        });
    });

    afterEach(() => {
        sessionStorage.clear();
        vi.restoreAllMocks();
    });

    it('drops a stale selection and loads the fallback organization', async () => {
        organizationSelection.set('weg');
        const selectionPerCall: (string | undefined)[] = [];
        vi.mocked(apiService.orgService.myGET)
            .mockImplementationOnce(async () => {
                selectionPerCall.push(organizationSelection.get());
                throw forbidden('ORGANIZATION_NOT_ACCESSIBLE');
            })
            .mockImplementationOnce(async () => {
                selectionPerCall.push(organizationSelection.get());
                return FALLBACK;
            });

        render(<App />);

        await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
        // The second request goes out without the stale slug, so the backend picks the fallback organization.
        expect(selectionPerCall).toEqual(['weg', undefined]);
        expect(useStore.getState().organization?.slug).toBe('gruenes-herz-ev');
        expect(useStore.getState().organizationError).toBe(false);
        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
    });

    it('remembers the organization it loaded', async () => {
        vi.mocked(apiService.orgService.myGET).mockResolvedValueOnce(FALLBACK);

        render(<App />);

        await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
    });

    it('shows the error screen without retrying when the account has no organization at all', async () => {
        vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));

        render(<App />);

        await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
        expect(apiService.orgService.myGET).toHaveBeenCalledTimes(1);
        expect(useStore.getState().organizationError).toBe(true);
    });

    it('retries only once when the fallback is refused, too', async () => {
        organizationSelection.set('weg');
        vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('ORGANIZATION_NOT_ACCESSIBLE'));

        render(<App />);

        await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
        expect(apiService.orgService.myGET).toHaveBeenCalledTimes(2);
        expect(useStore.getState().organizationError).toBe(true);
        expect(organizationSelection.get()).toBeUndefined();
    });

    describe('a person who manages associations but belongs to no organization', () => {
        const ASSOCIATIONS = [
            { slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' },
            { slug: 'bezirk-nord', name: 'Bezirk Nord', parentSlug: 'landesverband-beispiel' },
        ];

        it('lands in the first association overview instead of the error screen', async () => {
            const selectionPerCall: (string | undefined)[] = [];
            vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));
            vi.mocked(apiService.orgService.getMyVerbaende).mockImplementation(async () => {
                selectionPerCall.push(organizationSelection.get());
                return ASSOCIATIONS as Awaited<ReturnType<typeof apiService.orgService.getMyVerbaende>>;
            });

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(useStore.getState().organizationError).toBe(false);
            expect(useStore.getState().organization).toBeNull();
            expect(useStore.getState().associationHome).toBe('landesverband-beispiel');
            // Asked without an organization prefix: the person can act in none.
            expect(selectionPerCall).toEqual([undefined]);
        });

        it('drops a stale selection before asking for the associations', async () => {
            organizationSelection.set('weg');
            vi.mocked(apiService.orgService.myGET)
                .mockRejectedValueOnce(forbidden('ORGANIZATION_NOT_ACCESSIBLE'))
                .mockRejectedValueOnce(forbidden('NO_ORGANIZATION_ACCESS'));
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS as Awaited<ReturnType<typeof apiService.orgService.getMyVerbaende>>);

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(useStore.getState().associationHome).toBe('landesverband-beispiel');
            expect(organizationSelection.get()).toBeUndefined();
        });

        describe('a platform administrator who opened an association from the admin portal', () => {
            /** An access token whose realm roles contain the platform administrator's role. */
            const ADMIN_TOKEN = `x.${btoa(JSON.stringify({ realm_access: { roles: ['admin'] } }))}.y`;

            afterEach(() => {
                window.history.replaceState(null, '', '/');
            });

            it('lands in the opened association, which is none of their own', async () => {
                window.history.replaceState(null, '', '/verband/bezirk-nord');
                vi.mocked(authService.getAuthToken).mockReturnValue(ADMIN_TOKEN);
                vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));

                render(<App />);

                await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
                expect(useStore.getState().organizationError).toBe(false);
                expect(useStore.getState().associationHome).toBe('bezirk-nord');
                expect(apiService.orgService.getMyVerbaende).not.toHaveBeenCalled();
            });

            it('does not take the address for an association home of anyone else', async () => {
                window.history.replaceState(null, '', '/verband/bezirk-nord');
                vi.mocked(authService.getAuthToken).mockReturnValue('x.e30.y');
                vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));

                render(<App />);

                await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
                expect(useStore.getState().associationHome).toBeNull();
                expect(useStore.getState().organizationError).toBe(true);
            });
        });

        it('shows the error screen when the person manages no association either', async () => {
            vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(apiService.orgService.getMyVerbaende).toHaveBeenCalledTimes(1);
            expect(useStore.getState().organizationError).toBe(true);
            expect(useStore.getState().associationHome).toBeNull();
        });

        it('shows the error screen when the associations cannot be loaded', async () => {
            vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));
            vi.mocked(apiService.orgService.getMyVerbaende).mockRejectedValue(new Error('server down'));

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(useStore.getState().organizationError).toBe(true);
            expect(useStore.getState().associationHome).toBeNull();
        });

        it('does not ask for associations on a single-tenant installation', async () => {
            vi.mocked(fetchInstanceInfo).mockResolvedValueOnce({
                tenancy: 'single',
                setupRequired: false,
                organizationName: 'Test e.V.',
                setupRestricted: false,
                setupAllowed: false,
            });
            vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(apiService.orgService.getMyVerbaende).not.toHaveBeenCalled();
            expect(useStore.getState().organizationError).toBe(true);
        });

        it('asks again after the login whether this account may do a setup reserved for the configured owner', async () => {
            const restricted = { tenancy: 'single' as const, setupRequired: true, organizationName: null, setupRestricted: true };
            vi.mocked(fetchInstanceInfo)
                .mockResolvedValueOnce({ ...restricted, setupAllowed: false })
                .mockResolvedValueOnce({ ...restricted, setupAllowed: true });
            vi.mocked(apiService.orgService.myGET).mockRejectedValue(forbidden('NO_ORGANIZATION_ACCESS'));

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(fetchInstanceInfo).toHaveBeenCalledTimes(2);
            expect(useStore.getState().instance?.setupAllowed).toBe(true);
            expect(useStore.getState().organizationError).toBe(true);
        });

        it('does not ask for associations on any other failure', async () => {
            vi.mocked(apiService.orgService.myGET).mockRejectedValue(new Error('server down'));

            render(<App />);

            await waitFor(() => expect(useStore.getState().isInitialized).toBe(true));
            expect(apiService.orgService.getMyVerbaende).not.toHaveBeenCalled();
            expect(useStore.getState().organizationError).toBe(true);
        });
    });
});
