import { ApiException } from '@hopps/api-client';
import { describe, expect, it } from 'vitest';

import { memberConflict } from '../memberConflict';

function conflict(body: object | null): ApiException {
    return new ApiException('Conflict', 409, body ? JSON.stringify(body) : '', {}, null);
}

describe('memberConflict', () => {
    it('tells an existing member apart', () => {
        expect(memberConflict(conflict({ code: 'ALREADY_MEMBER', message: '…' }))).toBe('alreadyMember');
    });

    it('tells a changed invitation apart', () => {
        expect(memberConflict(conflict({ code: 'INVITATION_CHANGED', message: '…' }))).toBe('invitationChanged');
    });

    it('tells a name that only the person changes apart', () => {
        expect(memberConflict(conflict({ code: 'NAME_MANAGED_BY_PERSON', message: '…' }))).toBe('nameManagedByPerson');
    });

    it('says nothing more about any other conflict, so no text tells that an address is in use', () => {
        expect(memberConflict(conflict({ conflictingFields: ['email'] }))).toBe('other');
        expect(memberConflict(conflict(null))).toBe('other');
    });

    it('is no conflict for other errors', () => {
        expect(memberConflict(new ApiException('Server error', 500, '', {}, null))).toBeUndefined();
        expect(memberConflict(new Error('offline'))).toBeUndefined();
    });
});
