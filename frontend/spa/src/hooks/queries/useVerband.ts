import {
    NewManagerInput,
    NewVerbandInput,
    OrganizationInput,
    VerbandCategoryGroupCreateRequest,
    VerbandCategoryGroupImportRequest,
    VerbandCategoryGroupResponse,
    VerbandCategoryGroupUpdateRequest,
    VerbandCategoryValuesRequest,
    VerbandCategoryValueUpdateRequest,
} from '@hopps/api-client';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { profileKeys } from './useProfile';

import { useInstance } from '@/hooks/use-instance';
import apiService from '@/services/ApiService';

export const verbandKeys = {
    all: ['verbaende'] as const,
    mine: ['verbaende', 'mine'] as const,
    overview: (slug: string) => ['verbaende', 'overview', slug] as const,
    managers: (slug: string) => ['verbaende', 'overview', slug, 'managers'] as const,
    presets: (slug: string) => ['verbaende', 'overview', slug, 'presets'] as const,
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

/**
 * The category groups an association presets, and those of the associations above it, each with its categories. 404
 * without access, which the page shows itself.
 */
export function useVerbandPresets(slug: string | undefined) {
    return useQuery({
        queryKey: verbandKeys.presets(slug ?? ''),
        queryFn: () => apiService.orgService.getVerbandCategoryGroups(slug!),
        enabled: !!slug,
        retry: false,
        meta: { skipGlobalErrorHandler: true },
    });
}

/**
 * A change to an association's presets. A changed group the server answers with replaces the listed one at once, so the
 * editor shows it without waiting; the list is refreshed either way. Failures are not toasted globally: the page tells
 * the coded conflicts apart.
 */
function usePresetMutation<TVariables>(slug: string, mutationFn: (variables: TVariables) => Promise<VerbandCategoryGroupResponse | void>) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn,
        onSuccess: (group) => {
            if (group?.id != null) {
                queryClient.setQueryData<VerbandCategoryGroupResponse[]>(verbandKeys.presets(slug), (groups) =>
                    groups?.map((g) => (g.id === group.id ? group : g))
                );
            }
            return queryClient.invalidateQueries({ queryKey: verbandKeys.presets(slug) });
        },
        meta: { silent: true },
    });
}

/** Creates a preset, copied into every organization below the association. */
export function useCreateVerbandPreset(slug: string) {
    return usePresetMutation(slug, (body: VerbandCategoryGroupCreateRequest) => apiService.orgService.createVerbandCategoryGroup(slug, body));
}

/** Changes name, mandatory flag and rule of a preset (of one from above: only a stricter rule). */
export function useUpdateVerbandPreset(slug: string) {
    return usePresetMutation(slug, ({ id, body }: { id: number; body: VerbandCategoryGroupUpdateRequest }) =>
        apiService.orgService.updateVerbandCategoryGroup(id, slug, body)
    );
}

/** Withdraws the association's own preset; the organizations keep it as their own group. */
export function useWithdrawVerbandPreset(slug: string) {
    return usePresetMutation(slug, (id: number) => apiService.orgService.withdrawVerbandCategoryGroup(id, slug));
}

/** Adds categories to a preset, on the top level or under a top-level category. */
export function useAddVerbandPresetValues(slug: string) {
    return usePresetMutation(slug, ({ id, body }: { id: number; body: VerbandCategoryValuesRequest }) =>
        apiService.orgService.addVerbandCategoryValues(id, slug, body)
    );
}

/** Moves a category of a preset or sets whether it can be booked. */
export function useUpdateVerbandPresetValue(slug: string) {
    return usePresetMutation(slug, ({ id, valueId, body }: { id: number; valueId: number; body: VerbandCategoryValueUpdateRequest }) =>
        apiService.orgService.updateVerbandCategoryValue(id, slug, valueId, body)
    );
}

/** Withdraws a category with its subcategories; the organizations keep them as their own, hidden categories. */
export function useWithdrawVerbandPresetValue(slug: string) {
    return usePresetMutation(slug, ({ id, valueId }: { id: number; valueId: number }) => apiService.orgService.withdrawVerbandCategoryValue(id, slug, valueId));
}

/**
 * Imports the export file of a category group as a preset, or extends the preset it comes from. Failures are not toasted
 * globally: the dialog tells the coded conflicts apart.
 */
export function useImportVerbandPreset(slug: string) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (body: VerbandCategoryGroupImportRequest) => apiService.orgService.importVerbandCategoryGroup(slug, body),
        onSuccess: () => queryClient.invalidateQueries({ queryKey: verbandKeys.presets(slug) }),
        meta: { silent: true },
    });
}
