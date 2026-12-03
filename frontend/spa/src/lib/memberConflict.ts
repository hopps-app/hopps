import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

/**
 * What a 409 from inviting or correcting a member means:
 * - `alreadyMember`: the person already belongs to the organization (code `ALREADY_MEMBER`),
 * - `invitationChanged`: the invitation changed while the request ran, so the member list is outdated (code
 *   `INVITATION_CHANGED`),
 * - `nameManagedByPerson`: the name of a member who works in the organization changes only by the person, while the
 *   installation has several organizations (code `NAME_MANAGED_BY_PERSON`),
 * - `other`: any other conflict, shown with the general error text. No text says that an address is in use, since
 *   that would tell that an account exists.
 *
 * Undefined for anything but a 409.
 */
export type MemberConflict = 'alreadyMember' | 'invitationChanged' | 'nameManagedByPerson' | 'other';

export function memberConflict(error: unknown): MemberConflict | undefined {
    if (getErrorStatus(error) !== 409) return undefined;
    switch (getErrorBody(error)?.code) {
        case 'ALREADY_MEMBER':
            return 'alreadyMember';
        case 'INVITATION_CHANGED':
            return 'invitationChanged';
        case 'NAME_MANAGED_BY_PERSON':
            return 'nameManagedByPerson';
        default:
            return 'other';
    }
}
