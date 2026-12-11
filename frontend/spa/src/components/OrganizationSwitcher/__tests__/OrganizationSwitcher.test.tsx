import type { MyOrganizationResponse, MyVerbandResponse } from '@hopps/api-client';
import { useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { OrganizationSwitcher } from '..';

import { useUnsavedChangesWarning } from '@/hooks/use-unsaved-changes-warning';
import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';
import { useStore } from '@/store/store';
import { renderWithProviders, screen, userEvent, waitFor } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getMyOrganizations: vi.fn(),
            getMyVerbaende: vi.fn(),
            setMyCurrentOrganization: vi.fn().mockResolvedValue(undefined),
        },
    },
}));

function organizations(...entries: Partial<MyOrganizationResponse>[]): MyOrganizationResponse[] {
    return entries.map((entry) => ({ role: 'OWNER', current: false, ...entry }) as MyOrganizationResponse);
}

/** Stands in for a page holding a form with unsaved changes, e.g. the organization details. */
function DirtyForm() {
    useUnsavedChangesWarning(true);
    return null;
}

async function pickBuehnefrei() {
    await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
    await userEvent.click(await screen.findByRole('menuitemcheckbox', { name: /bühnefrei e\.v\./i }));
}

function CurrentPath() {
    return <span data-testid="path">{useLocation().pathname}</span>;
}

const TWO_ORGANIZATIONS = organizations(
    { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.' },
    { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', current: true }
);

describe('OrganizationSwitcher', () => {
    let assign: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockReset();
        vi.mocked(apiService.orgService.getMyVerbaende).mockReset().mockResolvedValue([]);
        useStore.setState({ organization: null, associationHome: null, instance: null });
        window.history.replaceState(null, '', '/dashboard');
        vi.mocked(apiService.orgService.setMyCurrentOrganization).mockClear();
        assign = vi.fn();
        vi.stubGlobal('location', { ...window.location, assign });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        sessionStorage.clear();
    });

    it('names a single organization and leads to its details', async () => {
        // The router reads the real location; the stub of beforeEach would freeze it.
        vi.unstubAllGlobals();
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
            organizations({ slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', current: true })
        );
        const onNavigated = vi.fn();
        renderWithProviders(
            <>
                <OrganizationSwitcher collapsed={false} onNavigated={onNavigated} />
                <CurrentPath />
            </>
        );

        const link = await screen.findByRole('button', { name: /organization details/i });
        expect(link).toHaveTextContent('Grünes Herz e.V.');
        expect(screen.queryByRole('button', { name: /switch organization/i })).not.toBeInTheDocument();

        await userEvent.click(link);

        await waitFor(() => expect(screen.getByTestId('path')).toHaveTextContent('/admin/ngo-details'));
        expect(onNavigated).toHaveBeenCalledTimes(1);
    });

    it('leads to the organization details from the menu as well', async () => {
        // The router reads the real location; the stub of beforeEach would freeze it.
        vi.unstubAllGlobals();
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(
            <>
                <OrganizationSwitcher collapsed={false} />
                <CurrentPath />
            </>
        );

        await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
        await userEvent.click(await screen.findByRole('menuitem', { name: /organization details/i }));

        await waitFor(() => expect(screen.getByTestId('path')).toHaveTextContent('/admin/ngo-details'));
        expect(apiService.orgService.setMyCurrentOrganization).not.toHaveBeenCalled();
    });

    it('marks an organization opened through support access', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
            organizations(
                { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', role: undefined, current: true, supportAccess: true },
                { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.' }
            )
        );
        renderWithProviders(<OrganizationSwitcher collapsed={false} />);

        await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));

        expect(await screen.findByRole('menuitemcheckbox', { name: /bühnefrei e\.v\..*support access/i })).toBeChecked();
        expect(screen.getByRole('menuitemcheckbox', { name: /grünes herz e\.v\./i })).not.toHaveAccessibleName(/support access/i);
    });

    it('lists the organizations and marks the current one', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(<OrganizationSwitcher collapsed={false} />);

        const trigger = await screen.findByRole('button', { name: /switch organization/i });
        // The trigger names the organization the app currently acts in.
        expect(trigger).toHaveTextContent('Grünes Herz e.V.');

        await userEvent.click(trigger);

        const current = await screen.findByRole('menuitemcheckbox', { name: /grünes herz e\.v\./i });
        const other = screen.getByRole('menuitemcheckbox', { name: /bühnefrei e\.v\./i });
        expect(current).toHaveAttribute('aria-checked', 'true');
        expect(current).toHaveTextContent(/current organization/i);
        expect(other).toHaveAttribute('aria-checked', 'false');
    });

    it('switches: stores the slug, saves it on the server and reloads to the dashboard', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(<OrganizationSwitcher collapsed={false} />);

        await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
        await userEvent.click(await screen.findByRole('menuitemcheckbox', { name: /bühnefrei e\.v\./i }));

        await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        expect(apiService.orgService.setMyCurrentOrganization).toHaveBeenCalledWith(expect.objectContaining({ slug: 'buehnefrei-ev' }));
        expect(organizationSelection.get()).toBe('buehnefrei-ev');
    });

    it('still switches when saving the selection on the server fails', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        vi.mocked(apiService.orgService.setMyCurrentOrganization).mockRejectedValueOnce(new Error('server down'));
        renderWithProviders(<OrganizationSwitcher collapsed={false} />);

        await pickBuehnefrei();

        // Only the default for later logins is lost; this tab acts in the new organization through its header.
        await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        expect(organizationSelection.get()).toBe('buehnefrei-ev');
    });

    it('does nothing when the user keeps unsaved changes', async () => {
        const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(
            <>
                <DirtyForm />
                <OrganizationSwitcher collapsed={false} />
            </>
        );

        await pickBuehnefrei();

        expect(confirmSpy).toHaveBeenCalledWith('You have unsaved changes. Are you sure you want to leave this page?');
        // The tab keeps acting in the organization whose data and form it still shows.
        expect(apiService.orgService.setMyCurrentOrganization).not.toHaveBeenCalled();
        expect(organizationSelection.get()).toBeUndefined();
        expect(assign).not.toHaveBeenCalled();
    });

    it('switches after the user agreed to drop unsaved changes, without the browser asking again', async () => {
        const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(true);
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(
            <>
                <DirtyForm />
                <OrganizationSwitcher collapsed={false} />
            </>
        );

        await pickBuehnefrei();

        await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
        expect(confirmSpy).toHaveBeenCalledTimes(1);
        expect(organizationSelection.get()).toBe('buehnefrei-ev');
        // The reload that follows must not raise the browser's own unsaved-changes prompt a second time.
        const unload = new Event('beforeunload', { cancelable: true });
        window.dispatchEvent(unload);
        expect(unload.defaultPrevented).toBe(false);
    });

    it('stays put when the current organization is picked again', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(<OrganizationSwitcher collapsed={false} />);

        await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
        await userEvent.click(await screen.findByRole('menuitemcheckbox', { name: /grünes herz e\.v\./i }));

        expect(apiService.orgService.setMyCurrentOrganization).not.toHaveBeenCalled();
        expect(assign).not.toHaveBeenCalled();
    });

    it('shows only the organization initial when the sidebar is collapsed', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
        renderWithProviders(<OrganizationSwitcher collapsed />);

        const trigger = await screen.findByRole('button', { name: /switch organization/i });
        expect(trigger).not.toHaveTextContent('Grünes Herz e.V.');
        expect(trigger).toHaveTextContent('G');
    });

    describe('with associations', () => {
        const ASSOCIATIONS = [{ slug: 'landesverband-beispiel', name: 'Landesverband Beispiel' }] as MyVerbandResponse[];

        it('shows up with a single organization once the user manages an association', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            renderWithProviders(<OrganizationSwitcher collapsed={false} />);

            await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));

            expect(await screen.findByRole('menuitem', { name: /landesverband beispiel/i })).toHaveTextContent(/association overview/i);
            expect(screen.getByRole('menuitemcheckbox', { name: /bühnefrei e\.v\./i })).toHaveAttribute('aria-checked', 'true');
        });

        it('opens the association overview without switching the organization', async () => {
            // The router reads the real location; the stub of beforeEach would freeze it.
            vi.unstubAllGlobals();
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            renderWithProviders(
                <>
                    <OrganizationSwitcher collapsed={false} />
                    <CurrentPath />
                </>
            );

            await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
            await userEvent.click(await screen.findByRole('menuitem', { name: /landesverband beispiel/i }));

            await waitFor(() => expect(screen.getByTestId('path')).toHaveTextContent('/verband/landesverband-beispiel'));
            expect(apiService.orgService.setMyCurrentOrganization).not.toHaveBeenCalled();
            expect(organizationSelection.get()).toBeUndefined();
        });

        it('tells the caller once it navigated to an association overview, e.g. to close the mobile drawer', async () => {
            vi.unstubAllGlobals();
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            const onNavigated = vi.fn();
            renderWithProviders(<OrganizationSwitcher collapsed={false} onNavigated={onNavigated} />);

            await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
            await userEvent.click(await screen.findByRole('menuitem', { name: /landesverband beispiel/i }));

            await waitFor(() => expect(onNavigated).toHaveBeenCalledTimes(1));
        });

        it('does not tell the caller when the user stays on a page with unsaved changes', async () => {
            vi.unstubAllGlobals();
            vi.spyOn(window, 'confirm').mockReturnValue(false);
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            const onNavigated = vi.fn();
            renderWithProviders(
                <>
                    <DirtyForm />
                    <OrganizationSwitcher collapsed={false} onNavigated={onNavigated} />
                </>
            );

            await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));
            await userEvent.click(await screen.findByRole('menuitem', { name: /landesverband beispiel/i }));

            expect(window.confirm).toHaveBeenCalled();
            expect(onNavigated).not.toHaveBeenCalled();
        });

        it('marks the organizations reached through an association', async () => {
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations(
                    { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', current: true },
                    { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', role: undefined, viaVerband: 'landesverband-beispiel' }
                )
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            renderWithProviders(<OrganizationSwitcher collapsed={false} />);

            await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));

            expect(await screen.findByRole('menuitemcheckbox', { name: /grünes herz e\.v\./i })).toHaveTextContent(/via landesverband beispiel/i);
            expect(screen.getByRole('menuitemcheckbox', { name: /bühnefrei e\.v\./i })).not.toHaveTextContent(/via/i);
        });

        it('names the association on screen while the user works in no organization, and switches into one', async () => {
            useStore.setState({ associationHome: 'landesverband-beispiel' });
            window.history.replaceState(null, '', '/verband/landesverband-beispiel');
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', role: undefined, viaVerband: 'landesverband-beispiel' })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            renderWithProviders(<OrganizationSwitcher collapsed={false} />);

            const trigger = await screen.findByRole('button', { name: /switch organization/i });
            expect(trigger).toHaveTextContent('Landesverband Beispiel');

            await userEvent.click(trigger);
            await userEvent.click(await screen.findByRole('menuitemcheckbox', { name: /grünes herz e\.v\./i }));

            await waitFor(() => expect(assign).toHaveBeenCalledWith('/dashboard'));
            expect(organizationSelection.get()).toBe('gruenes-herz-ev');
        });

        it('marks the association whose overview is shown as the current page', async () => {
            vi.unstubAllGlobals();
            window.history.replaceState(null, '', '/verband/landesverband-beispiel');
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
                organizations({ slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.', current: true })
            );
            vi.mocked(apiService.orgService.getMyVerbaende).mockResolvedValue(ASSOCIATIONS);
            renderWithProviders(<OrganizationSwitcher collapsed={false} />);

            await userEvent.click(await screen.findByRole('button', { name: /switch organization/i }));

            expect(await screen.findByRole('menuitem', { name: /landesverband beispiel/i })).toHaveAttribute('aria-current', 'page');
        });

        it('does not ask for associations on a single-tenant installation', async () => {
            useStore.setState({
                instance: { tenancy: 'single', setupRequired: false, organizationName: 'Test e.V.', setupRestricted: false, setupAllowed: false },
            });
            vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(TWO_ORGANIZATIONS);
            renderWithProviders(<OrganizationSwitcher collapsed={false} />);

            await screen.findByRole('button', { name: /switch organization/i });
            expect(apiService.orgService.getMyVerbaende).not.toHaveBeenCalled();
        });
    });
});
