import { NewManagerInput, NewVerbandInput, OrganizationInput } from '@hopps/api-client';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { profileKeys } from './useProfile';

import { useInstance } from '@/hooks/use-instance';
import apiService from '@/services/ApiService';

export const verbandKeys = {
    all: ['verbaende'] as const,
    mine: ['verbaende', 'mine'] as const,
    overview: (slug: string) => ['verbaende', 'overview', slug] as const,
    managers: (slug: string) => ['verbaende', 'overview', slug, 'managers'] as const,
};

/**
 * The associations the current user manages, directly or through an association above them. Associations exist only
 * on a multi-tenant installation, so a single-tenant one is not asked. A failure counts as none, without a toast: the
 * switcher then simply offers the organizations.
 */
export function useMyVerbaende() {
    const isMulti = useInstance().tenancy !== 'single';
    return useQuery({
        queryKey: verbandKeys.mine,
        queryFn: () => apiService.orgService.getMyVerbaende(),
        enabled: isMulti,
        staleTime: 60 * 1000,
        meta: { skipGlobalErrorHandler: true },
    });
}

/** The overview of an association: the association above, its sub-associations and organizations. 404 without access. */
export function useVerband(slug: string | undefined) {
    return useQuery({
        queryKey: verbandKeys.overview(slug ?? ''),
        queryFn: () => apiService.orgService.getVerband(slug!),
        enabled: !!slug,
        retry: false,
        meta: { skipGlobalErrorHandler: true },
    });
}

/** The managers of an association, with how far their appointment got. */
export function useVerbandManagers(slug: string) {
    return useQuery({
        queryKey: verbandKeys.managers(slug),
        queryFn: () => apiService.orgService.getVerbandManagers(slug),
    });
}

/**
 * Creates an organization in the association. Refreshes the overview and the switcher's organizations, which list it
 * from now on. Failures are not toasted globally: the dialog tells a taken name apart from other errors.
 */
export function useCreateVerbandVerein(slug: string) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (input: OrganizationInput) => apiService.orgService.createVerbandVerein(slug, input),
        onSuccess: () =>
            Promise.all([
                queryClient.invalidateQueries({ queryKey: verbandKeys.overview(slug) }),
                queryClient.invalidateQueries({ queryKey: profileKeys.organizations }),
            ]),
        meta: { silent: true },
    });
}

/** Creates a sub-association. Refreshes the overview and the switcher's associations. */
export function useCreateUnterverband(slug: string) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (input: NewVerbandInput) => apiService.orgService.createUnterverband(slug, input),
        onSuccess: () =>
            Promise.all([
                queryClient.invalidateQueries({ queryKey: verbandKeys.overview(slug) }),
                queryClient.invalidateQueries({ queryKey: verbandKeys.mine }),
            ]),
        meta: { silent: true },
    });
}

/** Appoints a manager of the association; refreshes the list of managers. */
export function useAppointVerbandManager(slug: string) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (input: NewManagerInput) => apiService.orgService.appointVerbandManager(slug, input),
        onSuccess: () => queryClient.invalidateQueries({ queryKey: verbandKeys.managers(slug) }),
        meta: { silent: true },
    });
}

/** Removes a manager of the association; refreshes the list of managers. */
export function useRemoveVerbandManager(slug: string) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (memberId: number) => apiService.orgService.removeVerbandManager(memberId, slug),
        onSuccess: () => queryClient.invalidateQueries({ queryKey: verbandKeys.managers(slug) }),
        meta: { silent: true },
    });
}
