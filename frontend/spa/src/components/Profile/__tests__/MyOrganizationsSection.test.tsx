import { ApiException, type MyOrganizationResponse } from '@hopps/api-client';
import type { ReactElement } from 'react';
import { I18nextProvider } from 'react-i18next';
import { BrowserRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { MyOrganizationsSection } from '../MyOrganizationsSection';

import { useUnsavedChangesWarning } from '@/hooks/use-unsaved-changes-warning';
import i18n from '@/i18n';
import { QueryProvider } from '@/providers/QueryProvider';
import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';
import { render, renderWithProviders, screen, userEvent, waitFor, within } from '@/test/test-utils';

const toast = vi.fn();

// The app's query provider toasts failed mutations through the same function, so a second toast would show up here.
vi.mock('@/hooks/use-toast', () => ({
    toast: (...args: unknown[]) => toast(...args),
    useToast: () => ({ toast }),
}));

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getMyOrganizations: vi.fn(),
            getMyVerbaende: vi.fn(),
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

/** Renders with the app's own query provider, whose global mutation error handler toasts unless a mutation opts out. */
function renderWithAppQueryProvider(ui: ReactElement) {
    return render(
        <QueryProvider>
            <I18nextProvider i18n={i18n}>
                <BrowserRouter>{ui}</BrowserRouter>
            </I18nextProvider>
        </QueryProvider>
    );
}

/** Stands in for the profile form with unsaved changes. */
function DirtyForm() {
    useUnsavedChangesWarning(true);
    return null;
}

/** Opens the confirmation for the organization's row and confirms it. */
async function leave(name: RegExp) {
    const row = (await screen.findByText(name)).closest('li') as HTMLElement;
    await userEvent.click(within(row).getByRole('button', { name: /leave organization/i }));
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(within(dialog).getByRole('button', { name: /^leave$/i }));
}

/** The answer when the last owner tries to leave. */
const LAST_OWNER = new ApiException('Conflict', 409, JSON.stringify({ code: 'LAST_OWNER', message: '…' }), {}, null);

describe('MyOrganizationsSection', () => {
    let assign: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockReset();
        vi.mocked(apiService.orgService.leaveMyOrganization).mockReset();
        vi.mocked(apiService.orgService.getMyVerbaende).mockReset().mockResolvedValue([]);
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

    it('offers no leaving for an organization reached through an association, which is no membership', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
            organizations(
                { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true },
                { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', role: undefined, viaVerband: 'landesverband-beispiel' }
            )
        );
        renderWithProviders(<MyOrganizationsSection />);

        const viaAssociation = (await screen.findByText('Grünes Herz e.V.')).closest('li') as HTMLElement;
        expect(within(viaAssociation).getByText(/through an association/i)).toBeInTheDocument();
        expect(within(viaAssociation).queryByRole('button', { name: /leave organization/i })).not.toBeInTheDocument();
        const own = screen.getByText('Bühnefrei e.V.').closest('li') as HTMLElement;
        expect(within(own).getByRole('button', { name: /leave organization/i })).toBeInTheDocument();
    });

    describe('the confirmation for the last membership', () => {
        /** Opens the confirmation for the organization's row and returns its text, without confirming. */
        async function confirmationFor(name: RegExp) {
            const row = (await screen.findByText(name)).closest('li') as HTMLElement;
            await userEvent.click(within(row).getByRole('button', { name: /leave organization/i }));
            return screen.findByRole('dialog');
        }

        it('says the personal details go when it is the only membership and nothing else is left', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true })
            );
            renderWithProviders(<MyOrganizationsSection />);

            const dialog = await confirmationFor(/bühnefrei e\.v\./i);
            await waitFor(() => expect(apiService.orgService.getMyVerbaende).toHaveBeenCalled());
            expect(dialog).toHaveTextContent(/personal details in hopps are deleted/i);
        });

        it('does not announce the deletion while it is still unknown whether the user manages an association', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockReturnValue(new Promise(() => {}));
            renderWithProviders(<MyOrganizationsSection />);

            const dialog = await confirmationFor(/bühnefrei e\.v\./i);
            expect(dialog).not.toHaveTextContent(/personal details/i);
        });

        it('does not count organizations reached through an association, and keeps the details of their manager', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations(
                    { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true },
                    { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', role: undefined, viaVerband: 'landesverband-beispiel' }
                )
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue([{ slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' }] as never);
            renderWithProviders(<MyOrganizationsSection />);

            const dialog = await confirmationFor(/bühnefrei e\.v\./i);
            expect(dialog).toHaveTextContent(/getting access again takes a new invitation/i);
            expect(dialog).not.toHaveTextContent(/personal details/i);
        });

        it('keeps the details of a manager whose association has no organization yet', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue([{ slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' }] as never);
            renderWithProviders(<MyOrganizationsSection />);

            await waitFor(() => expect(apiService.orgService.getMyVerbaende).toHaveBeenCalled());
            const dialog = await confirmationFor(/bühnefrei e\.v\./i);
            await waitFor(() => expect(dialog).not.toHaveTextContent(/personal details/i));
        });

        it('speaks of no deletion while another membership is left', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations(
                    { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: 'OWNER', current: true },
                    { slug: 'kaeltekrieger', name: 'Kältekrieger', role: 'VIEWER' }
                )
            );
            renderWithProviders(<MyOrganizationsSection />);

            const dialog = await confirmationFor(/kältekrieger/i);
            expect(dialog).not.toHaveTextContent(/personal details/i);
        });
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
        // No refetch under the prefix of the organization just left, which would only answer 403.
        expect(apiService.orgService.getMyOrganizations).toHaveBeenCalledTimes(1);
    });

    it('asks about unsaved changes before leaving the current organization', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        vi.mocked(apiService.orgService.leaveMyOrganization).mockResolvedValue(undefined);
        const confirm = vi.fn().mockReturnValueOnce(false).mockReturnValueOnce(true);
        vi.stubGlobal('confirm', confirm);
        renderWithProviders(
            <>
                <DirtyForm />
                <MyOrganizationsSection />
            </>
        );

        await leave(/grünes herz e\.v\./i);
        expect(confirm).toHaveBeenCalledTimes(1);
        expect(apiService.orgService.leaveMyOrganization).not.toHaveBeenCalled();
        expect(assign).not.toHaveBeenCalled();

        await leave(/grünes herz e\.v\./i);
        await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        expect(apiService.orgService.leaveMyOrganization).toHaveBeenCalledWith('gruenes-herz-ev');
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
        vi.mocked(apiService.orgService.leaveMyOrganization).mockRejectedValue(LAST_OWNER);
        organizationSelection.set('gruenes-herz-ev');
        renderWithProviders(<MyOrganizationsSection />);

        await leave(/grünes herz e\.v\./i);

        await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error', title: expect.stringMatching(/last owner/i) })));
        expect(assign).not.toHaveBeenCalled();
        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
    });

    it('shows the general error for any other conflict', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        vi.mocked(apiService.orgService.leaveMyOrganization).mockRejectedValue(new ApiException('Conflict', 409, '', {}, null));
        renderWithProviders(<MyOrganizationsSection />);

        await leave(/grünes herz e\.v\./i);

        await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error' })));
        expect(toast).not.toHaveBeenCalledWith(expect.objectContaining({ title: expect.stringMatching(/last owner/i) }));
    });

    it('shows a single error toast with the app query provider', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(BOTH);
        vi.mocked(apiService.orgService.leaveMyOrganization).mockRejectedValue(LAST_OWNER);
        renderWithAppQueryProvider(<MyOrganizationsSection />);

        await leave(/grünes herz e\.v\./i);

        await waitFor(() => expect(toast).toHaveBeenCalled());
        // Let the mutation cache's handler run, too.
        await new Promise((resolve) => setTimeout(resolve, 0));
        expect(toast).toHaveBeenCalledTimes(1);
        expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error', title: expect.stringMatching(/last owner/i) }));
    });
});
