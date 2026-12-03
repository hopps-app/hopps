import { MemberProfileInput, MyOrganizationResponse, MyProfileResponse } from '@hopps/api-client';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { permissionKeys } from './usePermissions';

import apiService from '@/services/ApiService';

export const profileKeys = {
    mine: ['member', 'me'] as const,
    organizations: ['my-organizations'] as const,
};

/**
 * The current user's profile: their details, organization, role and permissions. Needs an organization, so it is
 * switched off (`enabled: false`) for a manager of an association who belongs to none.
 */
export function useMyProfile({ enabled = true }: { enabled?: boolean } = {}) {
    return useQuery({
        queryKey: profileKeys.mine,
        queryFn: () => apiService.orgService.getMyProfile(),
        enabled,
    });
}

/** Saves name and phone number of the current user; refreshes the profile and the member list. */
export function useUpdateMyProfile() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (values: { firstName: string; lastName: string; phoneNumber: string }) => {
            const input = new MemberProfileInput();
            input.firstName = values.firstName;
            input.lastName = values.lastName;
            input.phoneNumber = values.phoneNumber;
            return apiService.orgService.updateMyProfile(input);
        },
        onSuccess: (profile: MyProfileResponse) => {
            queryClient.setQueryData(profileKeys.mine, profile);
            queryClient.invalidateQueries({ queryKey: ['organization'] });
            queryClient.invalidateQueries({ queryKey: permissionKeys.mine });
        },
    });
}

/**
 * The organizations the current user works in, with their role in each; `current` marks the one this tab acts in.
 * Organizations reached as a manager of their association carry `viaVerband` and no role.
 */
export function useMyOrganizations() {
    return useQuery({
        queryKey: profileKeys.organizations,
        queryFn: () => apiService.orgService.getMyOrganizations(),
    });
}

/**
 * Ends the current user's membership in an organization. After leaving another organization the list of their
 * organizations is refreshed; after leaving the current one it is not, since every request of the tab still names the
 * organization just left and would only get a 403 — the caller reloads instead. Failures are not toasted globally: the
 * caller tells the last owner apart from other errors.
 */
export function useLeaveOrganization() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (organization: MyOrganizationResponse) => apiService.orgService.leaveMyOrganization(organization.slug ?? ''),
        onSuccess: (_result, organization) => {
            if (!organization.current) return queryClient.invalidateQueries({ queryKey: profileKeys.organizations });
        },
        meta: { silent: true },
    });
}
