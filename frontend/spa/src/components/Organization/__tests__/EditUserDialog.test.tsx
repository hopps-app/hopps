import { OrganizationMemberResponse } from '@hopps/api-client';
import { describe, expect, it, vi } from 'vitest';

import { EditUserDialog } from '@/components/Organization/EditUserDialog';
import { renderWithProviders, screen } from '@/test/test-utils';

function member(status: 'ACTIVE' | 'INVITED'): OrganizationMemberResponse {
    return OrganizationMemberResponse.fromJS({ id: 7, firstName: 'Kim', lastName: 'Rakete', email: 'kim@example.test', role: 'TREASURER', status });
}

function renderDialog(status: 'ACTIVE' | 'INVITED') {
    renderWithProviders(<EditUserDialog member={member(status)} onClose={vi.fn()} onSubmit={vi.fn().mockResolvedValue(undefined)} />);
}

describe('EditUserDialog', () => {
    it('lets name and address of a pending invitation be corrected', () => {
        renderDialog('INVITED');

        expect(screen.getByLabelText(/First name/)).not.toHaveAttribute('readonly');
        expect(screen.getByLabelText(/Last name/)).not.toHaveAttribute('readonly');
        expect(screen.getByLabelText(/Email/)).not.toHaveAttribute('readonly');
    });

    it('keeps the address of an active member, who changes it themselves', () => {
        renderDialog('ACTIVE');

        expect(screen.getByLabelText(/First name/)).not.toHaveAttribute('readonly');
        expect(screen.getByLabelText(/Email/)).toHaveAttribute('readonly');
    });
});
