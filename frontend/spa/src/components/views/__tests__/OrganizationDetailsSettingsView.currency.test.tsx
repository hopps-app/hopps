import type { Organization } from '@hopps/api-client';
import { screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import OrganizationDetailsSettingsView from '../OrganizationDetailsSettingsView';

import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';
import { renderWithProviders } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            members: vi.fn().mockResolvedValue([]),
            getMyPermissions: vi.fn().mockResolvedValue(['VIEW_BOOKKEEPING', 'EDIT_BOOKKEEPING', 'MANAGE_ORGANIZATION', 'MANAGE_MEMBERS']),
            getMyVerbandAccess: vi.fn().mockResolvedValue({ managers: [] }),
            myGET: vi.fn(),
            myPUT: vi.fn(),
        },
    },
}));

function organization(overrides: Partial<Organization>): Organization {
    return { id: 1, slug: 'test-verein', name: 'Test e.V.', type: 'EINGETRAGENER_VEREIN', currency: 'EUR', ...overrides } as Organization;
}

/** The currency select is labelled; Radix renders its trigger as a combobox button. */
function currencySelect() {
    return screen.getByRole('combobox', { name: /accounting currency/i });
}

describe('OrganizationDetailsSettingsView – currency', () => {
    beforeEach(() => {
        useStore.setState({ organization: null, organizationError: false });
    });

    it('offers the currency for editing while the organization has no transactions', async () => {
        useStore.setState({ organization: organization({ currency: 'CHF', currencyLocked: false }) });
        renderWithProviders(<OrganizationDetailsSettingsView />);

        // The form is filled from the store in an effect; a value set that way must survive the Select's hidden
        // native mirror (see the empty-value guard in components/ui/Select.tsx).
        await waitFor(() => expect(currencySelect()).toHaveTextContent('Swiss franc (CHF)'));
        // Editable once the permissions have loaded.
        await waitFor(() => expect(currencySelect()).toBeEnabled());
        expect(screen.queryByTestId('currency-locked-note')).not.toBeInTheDocument();
        expect(screen.getByText(/can only be changed while no transaction and no bank account exist yet/i)).toBeInTheDocument();
    });

    it('locks the currency and explains why once transactions exist', async () => {
        useStore.setState({ organization: organization({ currency: 'EUR', currencyLocked: true }) });
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await waitFor(() => expect(currencySelect()).toBeDisabled());
        expect(currencySelect()).toHaveTextContent('Euro (€)');
        const note = screen.getByTestId('currency-locked-note');
        expect(note).toHaveTextContent(/cannot be changed/i);
        expect(note).toHaveTextContent(/please contact support/i);
    });

    it('reads the lock anew, because the store can be out of date after deleting an account', async () => {
        useStore.setState({ organization: organization({ currency: 'EUR', currencyLocked: true }) });
        vi.mocked(apiService.orgService.myGET).mockResolvedValueOnce(organization({ currency: 'EUR', currencyLocked: false }));
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await waitFor(() => expect(currencySelect()).toBeEnabled());
        expect(screen.queryByTestId('currency-locked-note')).not.toBeInTheDocument();
    });

    it('falls back to euro when the organization carries no currency yet', async () => {
        useStore.setState({ organization: organization({ currency: undefined }) });
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await waitFor(() => expect(currencySelect()).toHaveTextContent('Euro (€)'));
    });
});

describe('OrganizationDetailsSettingsView – roles', () => {
    beforeEach(() => {
        useStore.setState({ organization: organization({ currency: 'EUR', currencyLocked: false }), organizationError: false });
    });

    it('shows the organization details read-only to a reader', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValueOnce(['VIEW_BOOKKEEPING']);
        renderWithProviders(<OrganizationDetailsSettingsView />);

        await waitFor(() => expect(currencySelect()).toHaveTextContent('Euro (€)'));
        expect(currencySelect()).toBeDisabled();
        expect(screen.queryByRole('button', { name: /add user/i })).not.toBeInTheDocument();
    });

    it('lists the role of each member', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValueOnce(['VIEW_BOOKKEEPING']);
        vi.mocked(apiService.orgService.members).mockResolvedValueOnce([
            { id: 1, firstName: 'Anna', lastName: 'Gründerin', email: 'anna@example.test', status: 'ACTIVE', role: 'OWNER' },
            { id: 2, firstName: 'Ben', lastName: 'Leser', email: 'ben@example.test', status: 'ACTIVE', role: 'VIEWER' },
        ] as Awaited<ReturnType<typeof apiService.orgService.members>>);
        renderWithProviders(<OrganizationDetailsSettingsView />);

        expect(await screen.findByText('Owner')).toBeInTheDocument();
        expect(screen.getByText('Reader')).toBeInTheDocument();
    });

    const ACTIVE_AND_INVITED = [
        { id: 1, firstName: 'Anna', lastName: 'Gründerin', email: 'anna@example.test', status: 'ACTIVE', role: 'OWNER' },
        { id: 2, firstName: 'Ben', lastName: 'Eingeladen', email: 'ben@example.test', status: 'INVITED', role: 'VIEWER' },
    ] as Awaited<ReturnType<typeof apiService.orgService.members>>;

    it('offers no edit for an active member while there can be several organizations', async () => {
        useStore.setState({ instance: { tenancy: 'multi', setupRequired: false, organizationName: null, setupRestricted: false, setupAllowed: false } });
        vi.mocked(apiService.orgService.members).mockResolvedValueOnce(ACTIVE_AND_INVITED);
        renderWithProviders(<OrganizationDetailsSettingsView />);

        expect(await screen.findByRole('button', { name: 'Edit Ben Eingeladen' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Edit Anna Gründerin' })).not.toBeInTheDocument();
    });

    it('lets the admin edit an active member with a single organization', async () => {
        useStore.setState({
            instance: { tenancy: 'single', setupRequired: false, organizationName: 'Test e.V.', setupRestricted: false, setupAllowed: false },
        });
        vi.mocked(apiService.orgService.members).mockResolvedValueOnce(ACTIVE_AND_INVITED);
        renderWithProviders(<OrganizationDetailsSettingsView />);

        expect(await screen.findByRole('button', { name: 'Edit Anna Gründerin' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Edit Ben Eingeladen' })).toBeInTheDocument();
    });
});
