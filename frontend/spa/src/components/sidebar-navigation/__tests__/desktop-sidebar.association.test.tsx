import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import DesktopSidebar from '../desktop-sidebar';

import { useStore } from '@/store/store';
import { renderWithProviders, screen, userEvent, waitFor } from '@/test/test-utils';

/** Every api-client method the sidebar calls, by name. */
const calls = vi.hoisted(() => [] as string[]);

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: new Proxy(
            {},
            {
                get: (_target, method) => () => {
                    calls.push(String(method));
                    if (method === 'getMyVerbaende') return Promise.resolve([{ slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' }]);
                    return Promise.resolve([]);
                },
            }
        ),
    },
}));

vi.mock('@/services/auth/auth.service.ts', () => ({
    default: { logout: vi.fn().mockResolvedValue(undefined) },
}));

describe('DesktopSidebar for a person who manages associations but belongs to no organization', () => {
    beforeEach(() => {
        calls.length = 0;
        useStore.setState({
            organization: null,
            associationHome: 'landesverband-beispiel',
            isAuthenticated: true,
            user: { id: 'm', name: 'Maria Manager', email: 'maria@example.test' } as never,
        });
        window.history.replaceState(null, '', '/verband/landesverband-beispiel');
    });

    afterEach(() => {
        useStore.setState({ associationHome: null, isAuthenticated: false, user: null });
    });

    it('offers no organization pages and asks nothing that needs an organization', async () => {
        renderWithProviders(<DesktopSidebar collapsed={false} onToggle={vi.fn()} />);

        // The switcher leads to the association overviews and the organizations below them.
        expect(await screen.findByRole('button', { name: /switch organization/i })).toBeInTheDocument();
        expect(screen.queryByText('Receipts')).not.toBeInTheDocument();
        expect(screen.queryByText('Dashboard')).not.toBeInTheDocument();
        expect(screen.queryByText('NGO Details')).not.toBeInTheDocument();

        await waitFor(() => expect(calls).toContain('getMyVerbaende'));
        expect(new Set(calls)).toEqual(new Set(['getMyOrganizations', 'getMyVerbaende']));
    });

    it('keeps the settings and the logout in the user menu, but not the profile', async () => {
        renderWithProviders(<DesktopSidebar collapsed={false} onToggle={vi.fn()} />);

        await userEvent.click(screen.getByText('Maria Manager'));

        expect(await screen.findByText('Settings')).toBeInTheDocument();
        expect(screen.getByText(/log ?out/i)).toBeInTheDocument();
        expect(screen.queryByText('Profile')).not.toBeInTheDocument();
    });
});
