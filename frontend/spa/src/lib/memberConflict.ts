import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

/**
 * What a 409 from inviting or correcting a member means:
 * - `alreadyMember`: the person already belongs to the organization (code `ALREADY_MEMBER`),
 * - `invitationChanged`: the invitation changed while the request ran, so the member list is outdated (code
 *   `INVITATION_CHANGED`),
 * - `duplicate`: any other conflict, which for an invitation is an address in use.
 *
 * Undefined for anything but a 409.
 */
export type MemberConflict = 'alreadyMember' | 'invitationChanged' | 'duplicate';

export function memberConflict(error: unknown): MemberConflict | undefined {
    if (getErrorStatus(error) !== 409) return undefined;
    switch (getErrorBody(error)?.code) {
        case 'ALREADY_MEMBER':
            return 'alreadyMember';
        case 'INVITATION_CHANGED':
            return 'invitationChanged';
        default:
            return 'duplicate';
    }
}
