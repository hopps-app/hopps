import { ApiException, type MyOrganizationResponse } from '@hopps/api-client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { MyOrganizationsSection } from '../MyOrganizationsSection';

import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';
import { renderWithProviders, screen, userEvent, waitFor, within } from '@/test/test-utils';

const toast = vi.fn();

vi.mock('@/hooks/use-toast', () => ({
    useToast: () => ({ toast }),
}));

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getMyOrganizations: vi.fn(),
            leaveMyOrganization: vi.fn(),
        },
    },
}));

function organizations(...entries: Partial<MyOrganizationResponse>[]): MyOrganizationResponse[] {
    return entries.map((entry) => ({ role: 'TREASURER', current: false, ...entry }) as MyOrganizationResponse);
}

const BOTH = organizations(
    { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'VIEWER' },
    { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', role: 'OWNER', current: true }
);

/** Opens the confirmation for the organization's row and confirms it. */
async function leave(name: RegExp) {
    const row = (await screen.findByText(name)).closest('li') as HTMLElement;
    await userEvent.click(within(row).getByRole('button', { name: /leave organization/i }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(within(dialog).getByRole('button', { name: /^leave$/i }));
}

describe('MyOrganizationsSection', () => {
    let assign: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockReset();
        vi.mocked(apiService.orgService.leaveMyOrganization).mockReset();
        toast.mockReset();
        assign = vi.fn();
        vi.stubGlobal('location', { ...window.location, assign });
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        sessionStorage.clear();
    });

    it('lists the organizations with the role in each', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        renderWithProviders(<MyOrganizationsSection />);

        const other = (await screen.findByText('Bühnefrei e.V.')).closest('li') as HTMLElement;
        const current = screen.getByText('Grünes Herz e.V.').closest('li') as HTMLElement;
        expect(within(other).getByText('Reader')).toBeInTheDocument();
        expect(within(current).getByText('Owner')).toBeInTheDocument();
        expect(within(current).getByText(/current organization/i)).toBeInTheDocument();
    });

    it('leaves another organization after confirming and refreshes the list', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations)
            .mockResolvedValueOnce(BOTH)
            .mockResolvedValue(organizations({ slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', role: 'OWNER', current: true }));
        vi.mocked(apiService.orgService.leaveMyOrganization).mockResolvedValue(undefined);
        organizationSelection.set('gruenes-herz-ev');
        renderWithProviders(<MyOrganizationsSection />);

        await leave(/bühnefrei e\.v\./i);

        expect(apiService.orgService.leaveMyOrganization).toHaveBeenCalledWith('buehnefrei-ev');
        await waitFor(() => expect(screen.queryByText('Bühnefrei e.V.')).not.toBeInTheDocument());
        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
        expect(assign).not.toHaveBeenCalled();
        expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success' }));
    });

    it('drops the selection and reloads after leaving the current organization', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        vi.mocked(apiService.orgService.leaveMyOrganization).mockResolvedValue(undefined);
        organizationSelection.set('gruenes-herz-ev');
        renderWithProviders(<MyOrganizationsSection />);

        await leave(/grünes herz e\.v\./i);

        expect(apiService.orgService.leaveMyOrganization).toHaveBeenCalledWith('gruenes-herz-ev');
        await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        expect(organizationSelection.get()).toBeUndefined();
    });

    it('does nothing until confirmed', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        renderWithProviders(<MyOrganizationsSection />);

        const row = (await screen.findByText('Bühnefrei e.V.')).closest('li') as HTMLElement;
        await userEvent.click(within(row).getByRole('button', { name: /leave organization/i }));
        await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: /cancel/i }));

        expect(apiService.orgService.leaveMyOrganization).not.toHaveBeenCalled();
    });

    it('explains that the last owner cannot leave', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        vi.mocked(apiService.orgService.leaveMyOrganization).mockRejectedValue(new ApiException('Conflict', 409, '', {}, null));
        organizationSelection.set('gruenes-herz-ev');
        renderWithProviders(<MyOrganizationsSection />);

        await leave(/grünes herz e\.v\./i);

        await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error', title: expect.stringMatching(/last owner/i) })));
        expect(assign).not.toHaveBeenCalled();
        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
    });
});
