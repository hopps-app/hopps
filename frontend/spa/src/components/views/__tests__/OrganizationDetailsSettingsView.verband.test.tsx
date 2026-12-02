import type { Organization } from '@hopps/api-client';
import { screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import OrganizationDetailsSettingsView from '../OrganizationDetailsSettingsView';

import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';
import { renderWithProviders } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            members: vi.fn().mockResolvedValue([]),
            getMyPermissions: vi.fn().mockResolvedValue(['VIEW_BOOKKEEPING', 'EDIT_BOOKKEEPING', 'MANAGE_ORGANIZATION', 'MANAGE_MEMBERS', 'MANAGE_ROLES']),
            getMyVerbandAccess: vi.fn(),
            myGET: vi.fn(),
            myPUT: vi.fn(),
        },
    },
}));

const ORGANIZATION = { id: 1, slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', type: 'EINGETRAGENER_VEREIN', currency: 'EUR' } as Organization;

describe('OrganizationDetailsSettingsView – access through an association', () => {
    beforeEach(() => {
        useStore.setState({ organization: ORGANIZATION, organizationError: false });
        vi.mocked(apiService.orgService.getMyVerbandAccess).mockReset();
    });

    it('lists the managers of the association in a section of their own, without a way to remove them', async () => {
        vi.mocked(apiService.orgService.getMyVerbandAccess).mockResolvedValue({
            verband: { slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' },
            managers: ['Alice Muster', 'Bernd Beispiel'],
        } as Awaited<ReturnType<typeof apiService.orgService.getMyVerbandAccess>>);
        renderWithProviders(<OrganizationDetailsSettingsView />);

        const section = await screen.findByTestId('verband-access');
        expect(within(section).getByText(/access through landesverband beispiel/i)).toBeInTheDocument();
        expect(within(section).getByText('Alice Muster')).toBeInTheDocument();
        expect(within(section).getByText('Bernd Beispiel')).toBeInTheDocument();
        expect(within(section).queryByRole('button')).not.toBeInTheDocument();
    });

    it('shows no such section in an organization without association', async () => {
        vi.mocked(apiService.orgService.getMyVerbandAccess).mockResolvedValue({ verband: undefined, managers: [] } as unknown as Awaited<
            ReturnType<typeof apiService.orgService.getMyVerbandAccess>
        >);
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await waitFor(() => expect(apiService.orgService.getMyVerbandAccess).toHaveBeenCalled());
        await new Promise((resolve) => setTimeout(resolve, 0));
        expect(screen.queryByTestId('verband-access')).not.toBeInTheDocument();
    });
});
