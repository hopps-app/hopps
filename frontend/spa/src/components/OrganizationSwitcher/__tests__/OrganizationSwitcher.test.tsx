import type { MyOrganizationResponse } from '@hopps/api-client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { OrganizationSwitcher } from '..';

import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';
import { renderWithProviders, screen, userEvent, waitFor } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getMyOrganizations: vi.fn(),
            setMyCurrentOrganization: vi.fn().mockResolvedValue(undefined),
        },
    },
}));

function organizations(...entries: Partial<MyOrganizationResponse>[]): MyOrganizationResponse[] {
    return entries.map((entry) => ({ role: 'OWNER', current: false, ...entry }) as MyOrganizationResponse);
}

const TWO_ORGANIZATIONS = organizations(
    { slug: 'buehnefrei-ev', name: 'Bühnefrei e.V.' },
    { slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', current: true }
);

describe('OrganizationSwitcher', () => {
    let assign: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockReset();
        vi.mocked(apiService.orgService.setMyCurrentOrganization).mockClear();
        assign = vi.fn();
        vi.stubGlobal('location', { ...window.location, assign });
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        sessionStorage.clear();
    });

    it('renders nothing with a single organization', async () => {
        vi.mocked(apiService.orgService.getMyOrganizations).mockResolvedValue(
            organizations({ slug: 'gruenes-herz-ev', name: 'Grünes Herz e.V.', current: true })
        );
        const { container } = renderWithProviders(<OrganizationSwitcher collapsed={false} />);

        await waitFor(() => expect(apiService.orgService.getMyOrganizations).toHaveBeenCalled());
        // Give the query a moment to settle; the switcher must stay empty afterwards, too.
        await new Promise((resolve) => setTimeout(resolve, 0));
        expect(container).toBeEmptyDOMElement();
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
});
