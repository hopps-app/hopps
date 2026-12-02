import { OrganizationMemberResponse } from '@hopps/api-client';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { EditUserDialog } from '@/components/Organization/EditUserDialog';
import { useStore } from '@/store/store';
import { renderWithProviders, screen } from '@/test/test-utils';

function member(status: 'ACTIVE' | 'INVITED'): OrganizationMemberResponse {
    return OrganizationMemberResponse.fromJS({ id: 7, firstName: 'Kim', lastName: 'Rakete', email: 'kim@example.test', role: 'TREASURER', status });
}

function renderDialog(status: 'ACTIVE' | 'INVITED') {
    renderWithProviders(<EditUserDialog member={member(status)} onClose={vi.fn()} onSubmit={vi.fn().mockResolvedValue(undefined)} />);
}

describe('EditUserDialog', () => {
    beforeEach(() => {
        useStore.setState({ instance: { tenancy: 'multi', setupRequired: false, organizationName: null } });
    });

    it('leaves the name of an active member to the person while there can be several organizations', () => {
        renderDialog('ACTIVE');

        expect(screen.getByLabelText(/First name/)).toHaveAttribute('readonly');
        expect(screen.getByLabelText(/Last name/)).toHaveAttribute('readonly');
        expect(screen.getByText('After their first sign-in, the person changes their name and email address in their profile.')).toBeInTheDocument();
    });

    it('lets the name of a pending invitation be corrected', () => {
        renderDialog('INVITED');

        expect(screen.getByLabelText(/First name/)).not.toHaveAttribute('readonly');
        expect(screen.getByLabelText(/Last name/)).not.toHaveAttribute('readonly');
    });

    it('lets the admin correct the name of an active member with a single organization', () => {
        useStore.setState({ instance: { tenancy: 'single', setupRequired: false, organizationName: 'Musterverein e.V.' } });
        renderDialog('ACTIVE');

        expect(screen.getByLabelText(/First name/)).not.toHaveAttribute('readonly');
        expect(screen.getByLabelText(/Email/)).toHaveAttribute('readonly');
    });
});
