import type { Role } from '@hopps/api-client';
import type { TFunction } from 'i18next';

import type { SelectItem } from '@/components/ui/Select';

/** The roles that can be given, in the order they are offered. The auditor is hidden, so it is not among them. */
export const ASSIGNABLE_ROLES = ['OWNER', 'ADMIN', 'TREASURER', 'VIEWER'] as const satisfies readonly Role[];
export type AssignableRole = (typeof ASSIGNABLE_ROLES)[number];

/**
 * The entries of a role select, each with a line saying what the role allows. Everyone sees the owner role, but only
 * owners may hand it out, so for anyone else it is greyed out with a lock. A member who already holds the hidden
 * auditor role keeps it in their own select (`current`), so the field does not show an empty value.
 *
 * In an organization of an association the managers of the association act as its owners, and the owner role cannot
 * be given (`ownerAssignable: false`): it is left out, unless the member holds it already.
 */
export function roleSelectItems(
    t: TFunction,
    canManageOwners: boolean,
    current?: Role,
    { ownerAssignable = true }: { ownerAssignable?: boolean } = {}
): SelectItem[] {
    const assignable: Role[] = ownerAssignable || current === 'OWNER' ? [...ASSIGNABLE_ROLES] : ASSIGNABLE_ROLES.filter((role) => role !== 'OWNER');
    const roles: Role[] = current === 'AUDITOR' ? [...assignable, 'AUDITOR'] : assignable;
    return roles.map((role) => {
        const ownerOnly = role === 'OWNER' && !canManageOwners;
        return {
            value: role,
            label: t(`organization.details.users.roles.${role}.name`),
            description: ownerOnly ? t('organization.details.users.roles.ownerOnly') : t(`organization.details.users.roles.${role}.description`),
            disabled: ownerOnly,
            locked: ownerOnly,
        };
    });
}
