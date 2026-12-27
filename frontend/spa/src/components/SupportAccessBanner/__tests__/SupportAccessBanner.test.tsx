import type { MyProfileResponse } from '@hopps/api-client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { SupportAccessBanner } from '..';

import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';
import { renderWithProviders, screen, waitFor } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: { orgService: { getMyProfile: vi.fn() } },
}));

function profile(values: Partial<MyProfileResponse>): MyProfileResponse {
    return { firstName: 'Petra', lastName: 'Plattform', organizationName: 'Bühnefrei e.V.', supportAccess: false, ...values } as MyProfileResponse;
}

describe('SupportAccessBanner', () => {
    beforeEach(() => {
        vi.mocked(apiService.orgService.getMyProfile).mockReset();
        useStore.setState({ associationHome: null });
    });

    afterEach(() => {
        vi.unstubAllEnvs();
    });

    it('tells a platform admin that they work through support access, and where', async () => {
        vi.stubEnv('VITE_ADMIN_URL', '');
        vi.mocked(apiService.orgService.getMyProfile).mockResolvedValue(profile({ supportAccess: true }));
        renderWithProviders(<SupportAccessBanner />);

        const banner = await screen.findByRole('status');
        expect(banner).toHaveTextContent('Support access as platform admin');
        expect(banner).toHaveTextContent('Bühnefrei e.V.');
        // Without a configured admin portal there is nothing to link to.
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });

    it('links back to the admin portal when its address is configured', async () => {
        vi.stubEnv('VITE_ADMIN_URL', 'https://admin.example.test/');
        vi.mocked(apiService.orgService.getMyProfile).mockResolvedValue(profile({ supportAccess: true }));
        renderWithProviders(<SupportAccessBanner />);

        expect(await screen.findByRole('link', { name: 'To the admin portal' })).toHaveAttribute('href', 'https://admin.example.test');
    });

    it('shows nothing to a member', async () => {
        vi.mocked(apiService.orgService.getMyProfile).mockResolvedValue(profile({ supportAccess: false, role: 'OWNER' as never }));
        const { container } = renderWithProviders(<SupportAccessBanner />);

        await waitFor(() => expect(apiService.orgService.getMyProfile).toHaveBeenCalled());
        await new Promise((resolve) => setTimeout(resolve, 0));
        expect(container).toBeEmptyDOMElement();
    });

    it('does not ask for a profile for a manager of an association without organization', async () => {
        useStore.setState({ associationHome: 'landesverband' });
        const { container } = renderWithProviders(<SupportAccessBanner />);

        await new Promise((resolve) => setTimeout(resolve, 0));
        expect(apiService.orgService.getMyProfile).not.toHaveBeenCalled();
        expect(container).toBeEmptyDOMElement();
    });
});
