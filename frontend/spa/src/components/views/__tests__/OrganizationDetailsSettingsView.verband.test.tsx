import type { Organization } from '@hopps/api-client';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import OrganizationDetailsSettingsView from '../OrganizationDetailsSettingsView';

import apiService from '@/services/ApiService';
import { DEFAULT_INSTANCE } from '@/services/instance/instanceService';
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
        useStore.setState({ organization: ORGANIZATION, organizationError: false, instance: null });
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

    it('does not offer OWNER while it is still unknown whether the organization belongs to an association', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue([
            'VIEW_BOOKKEEPING',
            'EDIT_BOOKKEEPING',
            'MANAGE_ORGANIZATION',
            'MANAGE_MEMBERS',
            'MANAGE_ROLES',
            'MANAGE_OWNERS',
        ]);
        vi.mocked(apiService.orgService.members).mockResolvedValue([
            { id: 2, firstName: 'Ben', lastName: 'Leser', email: 'ben@example.test', status: 'ACTIVE', role: 'VIEWER' },
        ] as Awaited<ReturnType<typeof apiService.orgService.members>>);
        vi.mocked(apiService.orgService.getMyVerbandAccess).mockReturnValue(new Promise(() => {}));
        // jsdom lacks what Radix Select asks of the pointer.
        Element.prototype.hasPointerCapture = () => false;
        Element.prototype.setPointerCapture = () => {};
        Element.prototype.releasePointerCapture = () => {};
        Element.prototype.scrollIntoView = () => {};
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await userEvent.click(await screen.findByRole('combobox', { name: /role of ben leser/i }));

        expect(await screen.findByRole('option', { name: /admin/i })).toBeInTheDocument();
        expect(screen.queryByRole('option', { name: /owner/i })).not.toBeInTheDocument();
    });

    it('keeps OWNER out of the list when the lookup of the association fails', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue([
            'VIEW_BOOKKEEPING',
            'EDIT_BOOKKEEPING',
            'MANAGE_ORGANIZATION',
            'MANAGE_MEMBERS',
            'MANAGE_ROLES',
            'MANAGE_OWNERS',
        ]);
        vi.mocked(apiService.orgService.members).mockResolvedValue([
            { id: 2, firstName: 'Ben', lastName: 'Leser', email: 'ben@example.test', status: 'ACTIVE', role: 'VIEWER' },
        ] as Awaited<ReturnType<typeof apiService.orgService.members>>);
        vi.mocked(apiService.orgService.getMyVerbandAccess).mockRejectedValue(new Error('boom'));
        Element.prototype.hasPointerCapture = () => false;
        Element.prototype.setPointerCapture = () => {};
        Element.prototype.releasePointerCapture = () => {};
        Element.prototype.scrollIntoView = () => {};
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await waitFor(() => expect(apiService.orgService.getMyVerbandAccess).toHaveBeenCalled());
        await new Promise((resolve) => setTimeout(resolve, 50));
        await userEvent.click(await screen.findByRole('combobox', { name: /role of ben leser/i }));

        expect(await screen.findByRole('option', { name: /admin/i })).toBeInTheDocument();
        expect(screen.queryByRole('option', { name: /owner/i })).not.toBeInTheDocument();
    });

    it('does not ask for an association in a single-tenant installation, and offers OWNER', async () => {
        useStore.setState({ instance: { ...DEFAULT_INSTANCE, tenancy: 'single' } });
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue([
            'VIEW_BOOKKEEPING',
            'EDIT_BOOKKEEPING',
            'MANAGE_ORGANIZATION',
            'MANAGE_MEMBERS',
            'MANAGE_ROLES',
            'MANAGE_OWNERS',
        ]);
        vi.mocked(apiService.orgService.members).mockResolvedValue([
            { id: 2, firstName: 'Ben', lastName: 'Leser', email: 'ben@example.test', status: 'ACTIVE', role: 'VIEWER' },
        ] as Awaited<ReturnType<typeof apiService.orgService.members>>);
        Element.prototype.hasPointerCapture = () => false;
        Element.prototype.setPointerCapture = () => {};
        Element.prototype.releasePointerCapture = () => {};
        Element.prototype.scrollIntoView = () => {};
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await userEvent.click(await screen.findByRole('combobox', { name: /role of ben leser/i }));

        expect(await screen.findByRole('option', { name: /owner/i })).toBeInTheDocument();
        expect(apiService.orgService.getMyVerbandAccess).not.toHaveBeenCalled();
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
