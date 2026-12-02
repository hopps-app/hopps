import { useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import MobileSidebar from '../mobile-sidebar';

import { useStore } from '@/store/store';
import { renderWithProviders, screen, userEvent, waitFor } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: new Proxy(
            {},
            {
                get: (_target, method) => () => {
                    if (method === 'getMyVerbaende') return Promise.resolve([{ slug: 'bezirk-nord', name: 'Bezirk Nord' }]);
                    if (method === 'getMyOrganizations') {
                        return Promise.resolve([{ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true }]);
                    }
                    return Promise.resolve([]);
                },
            }
        ),
    },
}));

vi.mock('@/services/auth/auth.service.ts', () => ({
    default: { logout: vi.fn().mockResolvedValue(undefined) },
}));

function CurrentPath() {
    return <span data-testid="path">{useLocation().pathname}</span>;
}

describe('MobileSidebar', () => {
    beforeEach(() => {
        useStore.setState({ organization: null, associationHome: null });
        window.history.replaceState(null, '', '/dashboard');
    });

    afterEach(() => {
        window.history.replaceState(null, '', '/');
    });

    it('closes the drawer once an association overview is chosen in the switcher', async () => {
        renderWithProviders(
            <>
                <MobileSidebar />
                <CurrentPath />
            </>
        );

        await userEvent.click(screen.getByRole('button', { name: /open menu/i }));
        await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
        await userEvent.click(await screen.findByRole('menuitem', { name: /bezirk nord/i }));

        await waitFor(() => expect(screen.getByTestId('path')).toHaveTextContent('/verband/bezirk-nord'));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    });
});
