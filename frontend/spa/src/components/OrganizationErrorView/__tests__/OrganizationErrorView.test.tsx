import { ApiException } from '@hopps/api-client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { OrganizationErrorView } from '@/components/OrganizationErrorView';
import apiService from '@/services/ApiService';
import authService from '@/services/auth/auth.service';
import { fetchInstanceInfo } from '@/services/instance/instanceService';
import { useStore } from '@/store/store';
import { renderWithProviders, screen, userEvent } from '@/test/test-utils';

vi.mock('@/services/auth/auth.service', () => ({
    default: { logout: vi.fn().mockResolvedValue(undefined), getAuthToken: vi.fn() },
}));

vi.mock('@/services/ApiService', () => ({
    default: { orgService: { myPOST: vi.fn(), myGET: vi.fn(), getMyVerbaende: vi.fn() } },
}));

vi.mock('@/services/instance/instanceService', () => ({
    fetchInstanceInfo: vi.fn(),
}));

const SET_UP = { tenancy: 'single' as const, setupRequired: false, organizationName: 'Eigener Verein', setupRestricted: false, setupAllowed: false };

describe('OrganizationErrorView on a single-tenant installation during the initial setup', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        useStore.setState({
            instance: { tenancy: 'single', setupRequired: true, organizationName: null, setupRestricted: false, setupAllowed: true },
            organization: null,
            organizationError: true,
        });
        vi.mocked(fetchInstanceInfo).mockResolvedValue(SET_UP);
    });

    it('lets an existing account complete the setup and refreshes the instance', async () => {
        vi.mocked(apiService.orgService.myPOST).mockResolvedValue({ name: 'Eigener Verein' } as never);
        renderWithProviders(<OrganizationErrorView />);

        expect(screen.getByRole('heading', { name: 'Initial setup' })).toBeInTheDocument();

        await userEvent.type(screen.getByLabelText('Organization name'), 'Eigener Verein');
        await userEvent.click(screen.getByRole('button', { name: 'Complete setup' }));

        expect(apiService.orgService.myPOST).toHaveBeenCalled();
        expect(useStore.getState().instance).toEqual(SET_UP);
        expect(useStore.getState().organizationError).toBe(false);
    });

    it('hands over to the no-access screen when someone else completed the setup first', async () => {
        vi.mocked(apiService.orgService.myPOST).mockRejectedValue(new ApiException('Setup complete', 403, '{"code":"SETUP_COMPLETE"}', {}, null));
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.type(screen.getByLabelText('Organization name'), 'Eigener Verein');
        await userEvent.click(screen.getByRole('button', { name: 'Complete setup' }));

        // App.tsx shows the no-access screen once setupRequired is false and the account still has no organization.
        expect(useStore.getState().instance).toEqual(SET_UP);
        expect(useStore.getState().organizationError).toBe(true);
    });
});

describe('OrganizationErrorView for an account without an organization', () => {
    const reload = vi.fn();
    const noAccess = () => new ApiException('No access', 403, '{"code":"NO_ORGANIZATION_ACCESS"}', {}, null);

    beforeEach(() => {
        vi.clearAllMocks();
        vi.stubGlobal('location', { ...window.location, reload });
        useStore.setState({
            instance: { tenancy: 'multi', setupRequired: false, organizationName: null, setupRestricted: false, setupAllowed: false },
            organization: null,
            organizationError: true,
            user: { email: 'kim@example.test' } as never,
        });
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('asks first and shows no form, so nobody creates an organization by filling in what is there', () => {
        renderWithProviders(<OrganizationErrorView />);

        expect(screen.getByRole('heading', { name: 'Not part of an organization yet' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Wait for an invitation/ })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Create your own organization/ })).toBeInTheDocument();
        expect(screen.getByText('Signed in as kim@example.test')).toBeInTheDocument();
        expect(screen.queryByLabelText('Organization name')).not.toBeInTheDocument();
    });

    it('creates an organization only after that was chosen', async () => {
        vi.mocked(apiService.orgService.myPOST).mockResolvedValue({ name: 'Neuer Verein' } as never);
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.click(screen.getByRole('button', { name: /Create your own organization/ }));
        expect(screen.getByRole('heading', { name: 'Create organization' })).toHaveFocus();

        await userEvent.type(screen.getByLabelText('Organization name'), 'Neuer Verein');
        await userEvent.click(screen.getByRole('button', { name: 'Create organization' }));

        expect(apiService.orgService.myPOST).toHaveBeenCalled();
        expect(useStore.getState().organizationError).toBe(false);
    });

    it('leads back from the form to the choice', async () => {
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.click(screen.getByRole('button', { name: /Create your own organization/ }));
        await userEvent.click(screen.getByRole('button', { name: 'Back to the choice' }));

        expect(screen.getByRole('heading', { name: 'Not part of an organization yet' })).toBeInTheDocument();
        expect(screen.queryByLabelText('Organization name')).not.toBeInTheDocument();
    });

    it('tells someone waiting which address to pass on and that there is no invitation yet', async () => {
        vi.mocked(apiService.orgService.myGET).mockRejectedValue(noAccess());
        vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue([]);
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.click(screen.getByRole('button', { name: /Wait for an invitation/ }));
        expect(screen.getByText('kim@example.test')).toBeInTheDocument();
        expect(screen.queryByLabelText('Organization name')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', { name: 'Check again' }));

        expect(await screen.findByText('There is no invitation for this account yet.')).toBeInTheDocument();
        expect(reload).not.toHaveBeenCalled();
        expect(apiService.orgService.myPOST).not.toHaveBeenCalled();
    });

    it('starts the app over once the account was invited', async () => {
        vi.mocked(apiService.orgService.myGET).mockResolvedValue({ slug: 'neuer-verein' } as never);
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.click(screen.getByRole('button', { name: /Wait for an invitation/ }));
        await userEvent.click(screen.getByRole('button', { name: 'Check again' }));

        await vi.waitFor(() => expect(reload).toHaveBeenCalled());
    });

    it('starts the app over once the account was made a manager of an association', async () => {
        vi.mocked(apiService.orgService.myGET).mockRejectedValue(noAccess());
        vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue([{ slug: 'landesverband' }] as never);
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.click(screen.getByRole('button', { name: /Wait for an invitation/ }));
        await userEvent.click(screen.getByRole('button', { name: 'Check again' }));

        await vi.waitFor(() => expect(reload).toHaveBeenCalled());
    });
});

describe('OrganizationErrorView for a platform admin without an organization', () => {
    /** An access token with the given realm roles, as far as the view reads it. */
    const tokenWithRoles = (...roles: string[]) => `header.${btoa(JSON.stringify({ realm_access: { roles } }))}.signature`;

    beforeEach(() => {
        vi.clearAllMocks();
        useStore.setState({
            instance: { tenancy: 'multi', setupRequired: false, organizationName: null, setupRestricted: false, setupAllowed: false },
            organization: null,
            organizationError: true,
            user: { email: 'petra@example.test' } as never,
        });
        vi.mocked(authService.getAuthToken).mockReturnValue(tokenWithRoles('admin'));
    });

    afterEach(() => {
        vi.unstubAllEnvs();
    });

    it('points to the admin portal instead of offering to create an organization', () => {
        vi.stubEnv('VITE_ADMIN_URL', 'https://admin.example.test');
        renderWithProviders(<OrganizationErrorView />);

        expect(screen.getByRole('heading', { name: 'Platform admin without an organization' })).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'To the admin portal' })).toHaveAttribute('href', 'https://admin.example.test');
        expect(screen.queryByRole('button', { name: /Create your own organization/ })).not.toBeInTheDocument();
        expect(screen.queryByLabelText('Organization name')).not.toBeInTheDocument();
    });

    it('says where to open an organization when the address of the admin portal is not configured', () => {
        vi.stubEnv('VITE_ADMIN_URL', '');
        renderWithProviders(<OrganizationErrorView />);

        expect(screen.queryByRole('link')).not.toBeInTheDocument();
        expect(screen.getByText(/“Open organization” in the list of organizations/)).toBeInTheDocument();
    });

    it('still leads to the choice between waiting and creating', async () => {
        renderWithProviders(<OrganizationErrorView />);

        await userEvent.click(screen.getByRole('button', { name: 'Wait for an invitation or create an organization instead' }));

        expect(screen.getByRole('heading', { name: 'Not part of an organization yet' })).toHaveFocus();
        expect(screen.getByRole('button', { name: /Create your own organization/ })).toBeInTheDocument();
    });

    it('offers the usual choice to an account without the admin role', () => {
        vi.mocked(authService.getAuthToken).mockReturnValue(tokenWithRoles('user'));
        renderWithProviders(<OrganizationErrorView />);

        expect(screen.getByRole('heading', { name: 'Not part of an organization yet' })).toBeInTheDocument();
    });

    it('knows no platform admins on a single-tenant installation', () => {
        useStore.setState({ instance: { tenancy: 'single', setupRequired: true, organizationName: null, setupRestricted: false, setupAllowed: true } });
        renderWithProviders(<OrganizationErrorView />);

        expect(screen.getByRole('heading', { name: 'Initial setup' })).toBeInTheDocument();
    });
});
