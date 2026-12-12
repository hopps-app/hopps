import { ApiException, type VerbandOverviewResponse } from '@hopps/api-client';
import { QueryClientProvider } from '@tanstack/react-query';
import { I18nextProvider } from 'react-i18next';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { VerbandView } from '../VerbandView';

import { useUnsavedChangesWarning } from '@/hooks/use-unsaved-changes-warning';
import i18n from '@/i18n';
import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';
import { useStore } from '@/store/store';
import { createTestQueryClient, render, screen, userEvent, waitFor, within } from '@/test/test-utils';

const toast = vi.fn();

// The interface hides sub-associations for now (`@/lib/features`); the tests that show them switch them on.
const features = vi.hoisted(() => ({ subAssociations: false }));

vi.mock('@/lib/features', () => ({
    get SUB_ASSOCIATIONS_ENABLED() {
        return features.subAssociations;
    },
}));

vi.mock('@/hooks/use-toast', () => ({
    toast: (...args: unknown[]) => toast(...args),
    useToast: () => ({ toast }),
}));

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getVerband: vi.fn(),
            createVerbandVerein: vi.fn(),
            createUnterverband: vi.fn(),
            getVerbandManagers: vi.fn(),
            appointVerbandManager: vi.fn(),
            removeVerbandManager: vi.fn(),
            setMyCurrentOrganization: vi.fn().mockResolvedValue(undefined),
            getMyOrganizations: vi.fn().mockResolvedValue([]),
            getMyVerbaende: vi.fn().mockResolvedValue([]),
        },
    },
}));

const OVERVIEW = {
    slug: 'landesverband-beispiel',
    name: 'Landesverband Beispiel',
    parent: undefined,
    unterverbaende: [{ slug: 'bezirk-nord', name: 'Bezirk Nord' }],
    vereine: [
        { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', admins: ['Anna Muster', 'Ben Muster'], lastActivityAt: '2026-11-30T10:00:00Z' },
        { slug: 'kg-west', name: 'KG West', admins: [], lastActivityAt: undefined },
    ],
    canManage: true,
} as unknown as VerbandOverviewResponse;

const MANAGERS = [
    { id: 7, firstName: 'Alice', lastName: 'Muster', email: 'alice@example.test', status: 'ACTIVE' },
    { id: 8, firstName: 'Bernd', lastName: 'Beispiel', email: 'bernd@example.test', status: 'INVITED' },
] as Awaited<ReturnType<typeof apiService.orgService.getVerbandManagers>>;

function conflict(body: object) {
    return new ApiException('Conflict', 409, JSON.stringify(body), {}, null);
}

function CurrentPath() {
    return <span data-testid="path">{useLocation().pathname}</span>;
}

/** Stands in for a page holding a form with unsaved changes. */
function DirtyForm() {
    useUnsavedChangesWarning(true);
    return null;
}

/** In a memory router: the tests stub window.location to catch the reload into an organization. */
function renderView(path = '/verband/landesverband-beispiel', extra?: React.ReactNode) {
    return render(
        <QueryClientProvider client={createTestQueryClient()}>
            <I18nextProvider i18n={i18n}>
                <MemoryRouter initialEntries={[path]}>
                    {extra}
                    <Routes>
                        <Route path="/verband/:slug" element={<VerbandView />} />
                    </Routes>
                    <CurrentPath />
                </MemoryRouter>
            </I18nextProvider>
        </QueryClientProvider>
    );
}

describe('VerbandView', () => {
    let assign: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        vi.mocked(apiService.orgService.getVerband).mockReset().mockResolvedValue(OVERVIEW);
        vi.mocked(apiService.orgService.createVerbandVerein).mockReset();
        vi.mocked(apiService.orgService.createUnterverband).mockReset();
        vi.mocked(apiService.orgService.getVerbandManagers).mockReset().mockResolvedValue(MANAGERS);
        vi.mocked(apiService.orgService.appointVerbandManager).mockReset();
        vi.mocked(apiService.orgService.removeVerbandManager).mockReset();
        vi.mocked(apiService.orgService.setMyCurrentOrganization).mockClear();
        toast.mockReset();
        assign = vi.fn();
        vi.stubGlobal('location', { ...window.location, assign });
        useStore.setState({ user: { id: 'alice', name: 'Alice Muster', email: 'alice@example.test' } as never });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        sessionStorage.clear();
        useStore.setState({ user: null });
    });

    it('tells a platform administrator that they manage the association through support access', async () => {
        vi.mocked(apiService.orgService.getVerband).mockResolvedValue({ ...OVERVIEW, supportAccess: true } as VerbandOverviewResponse);
        renderView();

        const banner = await screen.findByTestId('support-access-banner');
        expect(banner).toHaveTextContent('Landesverband Beispiel');
    });

    it('shows no support banner to a manager', async () => {
        renderView();

        expect(await screen.findByText('Grünes Herz e.V.')).toBeInTheDocument();
        expect(screen.queryByTestId('support-access-banner')).not.toBeInTheDocument();
    });

    it('shows the association with its organizations', async () => {
        renderView();

        expect(await screen.findByRole('heading', { name: 'Landesverband Beispiel' })).toBeInTheDocument();
        expect(apiService.orgService.getVerband).toHaveBeenCalledWith('landesverband-beispiel');

        const organizations = screen.getByTestId('verband-vereine');
        expect(within(organizations).getByText(/organizations \(2\)/i)).toBeInTheDocument();
        const gruenesHerz = within(organizations).getByText('Grünes Herz e.V.').closest('li') as HTMLElement;
        expect(gruenesHerz).toHaveTextContent('Anna Muster, Ben Muster');
        expect(gruenesHerz).toHaveTextContent(/last active/i);
        const kgWest = within(organizations).getByText('KG West').closest('li') as HTMLElement;
        expect(kgWest).toHaveTextContent(/no admin yet/i);
    });

    it('leads to the category presets', async () => {
        renderView();

        await userEvent.click(await screen.findByRole('button', { name: /^category presets$/i }));

        expect(screen.getByTestId('path')).toHaveTextContent('/verband/landesverband-beispiel/vorgaben');
    });

    it('offers the presets only to managers', async () => {
        vi.mocked(apiService.orgService.getVerband).mockResolvedValue({ ...OVERVIEW, canManage: false } as VerbandOverviewResponse);
        renderView();

        expect(await screen.findByRole('heading', { name: 'Landesverband Beispiel' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /category presets/i })).not.toBeInTheDocument();
    });

    it('says so when the association does not exist or is not managed by the user', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.mocked(apiService.orgService.getVerband).mockRejectedValue(new ApiException('Not Found', 404, '', {}, null));
        renderView();

        expect(await screen.findByText(/association was not found/i)).toBeInTheDocument();
    });

    it('opens an organization like the switcher: selection, saved on the server, reload to the dashboard', async () => {
        renderView();

        await userEvent.click(await screen.findByRole('button', { name: /open grünes herz e\.v\./i }));

        await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        expect(apiService.orgService.setMyCurrentOrganization).toHaveBeenCalledWith(expect.objectContaining({ slug: 'gruenes-herz-ev' }));
        expect(organizationSelection.get()).toBe('gruenes-herz-ev');
    });

    it('keeps the current organization when the user keeps unsaved changes', async () => {
        vi.spyOn(window, 'confirm').mockReturnValue(false);
        renderView('/verband/landesverband-beispiel', <DirtyForm />);

        await userEvent.click(await screen.findByRole('button', { name: /open grünes herz e\.v\./i }));

        expect(apiService.orgService.setMyCurrentOrganization).not.toHaveBeenCalled();
        expect(organizationSelection.get()).toBeUndefined();
        expect(assign).not.toHaveBeenCalled();
    });

    describe('creating an organization', () => {
        async function openAndFill(name: string) {
            renderView();
            await userEvent.click(await screen.findByRole('button', { name: /create organization/i }));
            const dialog = await screen.findByRole('dialog');
            await userEvent.type(within(dialog).getByLabelText(/organization name/i), name);
            await userEvent.click(within(dialog).getByRole('button', { name: /^create$/i }));
            return dialog;
        }

        it('creates it in the association and refreshes the overview', async () => {
            vi.mocked(apiService.orgService.createVerbandVerein).mockResolvedValue({ slug: 'kg-sued', name: 'KG Süd' } as never);

            await openAndFill('KG Süd');

            await waitFor(() =>
                expect(apiService.orgService.createVerbandVerein).toHaveBeenCalledWith(
                    'landesverband-beispiel',
                    expect.objectContaining({ name: 'KG Süd', slug: 'kg-sud', type: 'EINGETRAGENER_VEREIN', country: 'DE' })
                )
            );
            await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
            await waitFor(() => expect(apiService.orgService.getVerband).toHaveBeenCalledTimes(2));
            expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success' }));
        });

        it('explains a name that is taken already', async () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});
            vi.mocked(apiService.orgService.createVerbandVerein).mockRejectedValue(conflict({ conflictingFields: ['slug'] }));

            const dialog = await openAndFill('KG Nord');

            expect(await within(dialog).findByText(/already exists/i)).toBeInTheDocument();
        });
    });

    it('shows nothing of sub-associations while they are hidden', async () => {
        vi.mocked(apiService.orgService.getVerband).mockResolvedValue({
            ...OVERVIEW,
            parent: { slug: 'bundesverband', name: 'Bundesverband' },
        } as unknown as VerbandOverviewResponse);
        renderView();

        expect(await screen.findByRole('heading', { name: 'Landesverband Beispiel' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /create organization/i })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /create sub-association/i })).not.toBeInTheDocument();
        expect(screen.queryByText(/sub-associations/i)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Bezirk Nord' })).not.toBeInTheDocument();
        expect(screen.queryByText(/part of/i)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /bundesverband/i })).not.toBeInTheDocument();
    });

    describe('with sub-associations shown', () => {
        beforeEach(() => {
            features.subAssociations = true;
        });

        afterEach(() => {
            features.subAssociations = false;
        });

        it('lists the sub-associations', async () => {
            renderView();

            expect(await screen.findByRole('button', { name: 'Bezirk Nord' })).toBeInTheDocument();
        });

        it('names the association above and leads there', async () => {
            vi.mocked(apiService.orgService.getVerband).mockResolvedValue({
                ...OVERVIEW,
                slug: 'bezirk-nord',
                name: 'Bezirk Nord',
                parent: { slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' },
                unterverbaende: [],
                vereine: [],
            } as unknown as VerbandOverviewResponse);
            renderView('/verband/bezirk-nord');

            const parentLink = await screen.findByRole('button', { name: /landesverband beispiel/i });
            expect(screen.getByText(/no sub-associations/i)).toBeInTheDocument();
            await userEvent.click(parentLink);

            expect(screen.getByTestId('path')).toHaveTextContent('/verband/landesverband-beispiel');
        });

        it('shows no link up when the API names no parent, as for a manager who does not manage it', async () => {
            vi.mocked(apiService.orgService.getVerband).mockResolvedValue({
                ...OVERVIEW,
                slug: 'bezirk-nord',
                name: 'Bezirk Nord',
                parent: null,
                unterverbaende: [],
                vereine: [],
            } as unknown as VerbandOverviewResponse);
            renderView('/verband/bezirk-nord');

            expect(await screen.findByRole('heading', { name: 'Bezirk Nord' })).toBeInTheDocument();
            expect(screen.queryByText(/part of/i)).not.toBeInTheDocument();
            expect(screen.queryByRole('button', { name: /landesverband/i })).not.toBeInTheDocument();
        });

        it('creates a sub-association', async () => {
            vi.mocked(apiService.orgService.createUnterverband).mockResolvedValue({ slug: 'bezirk-sued', name: 'Bezirk Süd' } as never);
            renderView();

            await userEvent.click(await screen.findByRole('button', { name: /create sub-association/i }));
            const dialog = await screen.findByRole('dialog');
            await userEvent.type(within(dialog).getByLabelText(/^name/i), 'Bezirk Süd');
            await userEvent.click(within(dialog).getByRole('button', { name: /^create$/i }));

            await waitFor(() =>
                expect(apiService.orgService.createUnterverband).toHaveBeenCalledWith(
                    'landesverband-beispiel',
                    expect.objectContaining({ name: 'Bezirk Süd', slug: 'bezirk-sud' })
                )
            );
            await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        });
    });

    describe('managers', () => {
        async function openManagers() {
            renderView();
            await userEvent.click(await screen.findByRole('button', { name: /^managers$/i }));
            return screen.findByRole('dialog');
        }

        it('lists the managers with their status', async () => {
            const dialog = await openManagers();

            const bernd = (await within(dialog).findByText('Bernd Beispiel')).closest('li') as HTMLElement;
            expect(bernd).toHaveTextContent('bernd@example.test');
            expect(bernd).toHaveTextContent(/invited/i);
            expect(apiService.orgService.getVerbandManagers).toHaveBeenCalledWith('landesverband-beispiel');
        });

        it('appoints a manager', async () => {
            vi.mocked(apiService.orgService.appointVerbandManager).mockResolvedValue(MANAGERS[1]);
            const dialog = await openManagers();

            await userEvent.type(within(dialog).getByLabelText(/first name/i), 'Carla');
            await userEvent.type(within(dialog).getByLabelText(/last name/i), 'Neu');
            await userEvent.type(within(dialog).getByLabelText(/email/i), 'carla@example.test');
            await userEvent.click(within(dialog).getByRole('button', { name: /appoint/i }));

            await waitFor(() =>
                expect(apiService.orgService.appointVerbandManager).toHaveBeenCalledWith(
                    'landesverband-beispiel',
                    expect.objectContaining({ firstName: 'Carla', lastName: 'Neu', email: 'carla@example.test' })
                )
            );
            await waitFor(() => expect(apiService.orgService.getVerbandManagers).toHaveBeenCalledTimes(2));
        });

        it('says when the person manages the association already', async () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});
            vi.mocked(apiService.orgService.appointVerbandManager).mockRejectedValue(conflict({ code: 'ALREADY_MANAGER' }));
            const dialog = await openManagers();

            await userEvent.type(within(dialog).getByLabelText(/first name/i), 'Bernd');
            await userEvent.type(within(dialog).getByLabelText(/last name/i), 'Beispiel');
            await userEvent.type(within(dialog).getByLabelText(/email/i), 'bernd@example.test');
            await userEvent.click(within(dialog).getByRole('button', { name: /appoint/i }));

            expect(await within(dialog).findByText(/already manages this association/i)).toBeInTheDocument();
        });

        it('removes a manager after confirming', async () => {
            vi.mocked(apiService.orgService.removeVerbandManager).mockResolvedValue(undefined);
            const dialog = await openManagers();

            await userEvent.click(await within(dialog).findByRole('button', { name: /remove bernd beispiel/i }));
            await userEvent.click(await screen.findByRole('button', { name: /^remove$/i }));

            await waitFor(() => expect(apiService.orgService.removeVerbandManager).toHaveBeenCalledWith(8, 'landesverband-beispiel'));
            await waitFor(() => expect(apiService.orgService.getVerbandManagers).toHaveBeenCalledTimes(2));
            expect(assign).not.toHaveBeenCalled();
        });

        it('explains that the last manager cannot leave', async () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});
            vi.mocked(apiService.orgService.removeVerbandManager).mockRejectedValue(conflict({ code: 'LAST_MANAGER' }));
            const dialog = await openManagers();

            await userEvent.click(await within(dialog).findByRole('button', { name: /remove alice muster/i }));
            await userEvent.click(await screen.findByRole('button', { name: /^remove$/i }));

            await waitFor(() =>
                expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error', title: expect.stringMatching(/last manager/i) }))
            );
        });

        it('reloads after the users removed themselves, as they may no longer see the association', async () => {
            vi.mocked(apiService.orgService.removeVerbandManager).mockResolvedValue(undefined);
            const dialog = await openManagers();

            await userEvent.click(await within(dialog).findByRole('button', { name: /remove alice muster/i }));
            await userEvent.click(await screen.findByRole('button', { name: /^remove$/i }));

            await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        });
    });
});
