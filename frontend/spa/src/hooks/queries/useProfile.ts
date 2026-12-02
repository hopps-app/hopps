import { MemberProfileInput, MyProfileResponse } from '@hopps/api-client';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { permissionKeys } from './usePermissions';

import apiService from '@/services/ApiService';

export const profileKeys = {
    mine: ['member', 'me'] as const,
    organizations: ['my-organizations'] as const,
};

/** The current user's profile: their details, organization, role and permissions. */
export function useMyProfile() {
    return useQuery({
        queryKey: profileKeys.mine,
        queryFn: () => apiService.orgService.getMyProfile(),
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

/** The organizations the current user is a member of, with their role in each; `current` marks the one this tab acts in. */
export function useMyOrganizations() {
    return useQuery({
        queryKey: profileKeys.organizations,
        queryFn: () => apiService.orgService.getMyOrganizations(),
    });
}

/** Ends the current user's membership in an organization; refreshes the list of their organizations. */
export function useLeaveOrganization() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (slug: string) => apiService.orgService.leaveMyOrganization(slug),
        onSuccess: () => queryClient.invalidateQueries({ queryKey: profileKeys.organizations }),
    });
}
