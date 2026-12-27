import type { Organization } from '@hopps/api-client';
import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import OrganizationDetailsSettingsView from '../OrganizationDetailsSettingsView';

import apiService from '@/services/ApiService';
import { DEFAULT_INSTANCE } from '@/services/instance/instanceService';
import { useStore } from '@/store/store';
import { renderWithProviders } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            members: vi.fn(),
            getMyPermissions: vi
                .fn()
                .mockResolvedValue(['VIEW_BOOKKEEPING', 'EDIT_BOOKKEEPING', 'MANAGE_ORGANIZATION', 'MANAGE_MEMBERS', 'MANAGE_ROLES', 'MANAGE_OWNERS']),
            getMyVerbandAccess: vi.fn(),
            myGET: vi.fn(),
            myPUT: vi.fn(),
        },
    },
}));

const ORGANIZATION = { id: 1, slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', type: 'EINGETRAGENER_VEREIN', currency: 'EUR' } as Organization;

describe('OrganizationDetailsSettingsView – roles from Authentik groups', () => {
    beforeEach(() => {
        useStore.setState({ organization: ORGANIZATION, organizationError: false, instance: { ...DEFAULT_INSTANCE, tenancy: 'single' } });
        vi.mocked(apiService.orgService.members).mockResolvedValue([
            { id: 2, firstName: 'Ben', lastName: 'Leser', email: 'ben@example.test', status: 'ACTIVE', role: 'VIEWER', roleFromIdentityProvider: true },
            { id: 3, firstName: 'Kim', lastName: 'Kasse', email: 'kim@example.test', status: 'ACTIVE', role: 'TREASURER', roleFromIdentityProvider: false },
        ] as Awaited<ReturnType<typeof apiService.orgService.members>>);
    });

    it('shows a role from a group without a way to change or remove it', async () => {
        renderWithProviders(<OrganizationDetailsSettingsView />);

        // The member with a role given in hopps can still be changed and removed.
        expect(await screen.findByRole('combobox', { name: /role of kim kasse/i })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /remove kim kasse/i })).toBeInTheDocument();

        const role = screen.getByTestId('role-from-identity-provider');
        expect(role).toHaveTextContent(/reader/i);
        expect(role).toHaveAttribute('title', expect.stringMatching(/authentik/i));
        expect(screen.queryByRole('combobox', { name: /role of ben leser/i })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /remove ben leser/i })).not.toBeInTheDocument();
    });
});
