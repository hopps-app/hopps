import {
    CategoryGroupCreateRequest,
    CategoryGroupImportRequest,
    CategoryGroupPresetRequest,
    CategoryGroupResponse,
    CategoryGroupUpdateRequest,
    CategoryGroupValueCreateRequest,
    CategoryGroupValuePresetRequest,
    CategoryGroupValueUpdateRequest,
    ExtensionRule,
    ValueSort,
} from '@hopps/api-client';
import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { SETUP_PROGRESS_KEY } from '@/components/Dashboard/setupProgressKey';
import apiService from '@/services/ApiService';

/** Which values a list shows. Without a scope that is all of them, as the administration needs it. */
export type CategoryValueScope = {
    /** Leave out hidden values, for pickers on new bookings. */
    selection?: boolean;
    /** Only top-level values, the candidates for a parent. */
    topLevel?: boolean;
    /** The order of the list; as the values were added when not given. */
    sort?: ValueSort;
};

export const categoryGroupKeys = {
    all: ['category-groups'] as const,
    lists: () => [...categoryGroupKeys.all, 'list'] as const,
    values: (groupId: number, query: string, scope: CategoryValueScope = {}) => [...categoryGroupKeys.all, 'values', groupId, query, scope] as const,
};

/** All category groups of the current organization (lightweight — no value lists). */
export function useCategoryGroups() {
    return useQuery({
        queryKey: categoryGroupKeys.lists(),
        queryFn: () => apiService.orgService.categoryGroupsAll(undefined),
    });
}

/** Category groups that apply to a bommel: assigned to it or inherited from an ancestor. */
export function useApplicableCategoryGroups(bommelId: number | undefined) {
    return useQuery({
        queryKey: [...categoryGroupKeys.all, 'bommel', bommelId ?? 0],
        queryFn: () => apiService.orgService.categoryGroupsAll(bommelId),
        enabled: bommelId != null && bommelId > 0,
    });
}

/** Templates the organization can start a group from (maintained in the admin app), with a short value preview. */
export function useCategoryGroupTemplates() {
    return useQuery({
        queryKey: [...categoryGroupKeys.all, 'templates'],
        queryFn: () => apiService.orgService.listCategoryGroupTemplates(),
    });
}

/** One template with all of its values, to pre-fill the group dialog. */
export function useCategoryGroupTemplate(templateId: number | undefined) {
    return useQuery({
        queryKey: [...categoryGroupKeys.all, 'templates', templateId ?? 0],
        queryFn: () => apiService.orgService.getCategoryGroupTemplate(templateId as number),
        enabled: !!templateId,
    });
}

/**
 * Searchable, paginated values of a single group — the source for the value picker. Kept small (server-side search)
 * so it scales to very large value sets (e.g. a whole SKR04 chart of accounts).
 */
export function useCategoryGroupValues(groupId: number | undefined, query: string, enabled = true, scope: CategoryValueScope = {}) {
    return useQuery({
        queryKey: categoryGroupKeys.values(groupId ?? 0, query, scope),
        // api-client orders params alphabetically: valuesGET(id, page, query, selection, size, sort, topLevel)
        queryFn: () => apiService.orgService.valuesGET(groupId as number, 0, query || undefined, scope.selection, 50, scope.sort, scope.topLevel),
        enabled: enabled && !!groupId,
    });
}

/** Page size of the group editor's category list */
const VALUE_PAGE_SIZE = 50;

/**
 * All categories of a group for the editor, page by page: the next page is loaded on demand (as the list scrolls), so
 * groups with many categories are complete without loading everything at once. Lives under the same key prefix as the
 * other queries, so every change to a group refreshes it.
 */
export function useCategoryGroupValuesInfinite(groupId: number | undefined, query: string, enabled = true, scope: CategoryValueScope = {}) {
    return useInfiniteQuery({
        queryKey: [...categoryGroupKeys.all, 'values-infinite', groupId ?? 0, query, scope] as const,
        initialPageParam: 0,
        // api-client orders params alphabetically: valuesGET(id, page, query, selection, size, sort, topLevel)
        queryFn: ({ pageParam }) =>
            apiService.orgService.valuesGET(groupId as number, pageParam, query || undefined, scope.selection, VALUE_PAGE_SIZE, scope.sort, scope.topLevel),
        getNextPageParam: (lastPage, pages) => {
            const loaded = pages.reduce((sum, page) => sum + (page.items?.length ?? 0), 0);
            return (lastPage.items?.length ?? 0) > 0 && loaded < (lastPage.total ?? 0) ? pages.length : undefined;
        },
        // While another search loads, the list of the previous one stays (no flash of an empty list), but never one of
        // another group: the key's third part is the group id
        placeholderData: (previous, previousQuery) => (previousQuery?.queryKey[2] === (groupId ?? 0) ? previous : undefined),
        enabled: enabled && !!groupId,
    });
}

/**
 * Aggregated report for one group: per-value income/expense/count sums over an optional transaction-date range, plus
 * the overall totals. Drives the reports view.
 */
export function useCategoryGroupReport(groupId: number | undefined, startDate: string, endDate: string, bommelIds: number[] = []) {
    return useQuery({
        queryKey: [...categoryGroupKeys.all, 'report', groupId ?? 0, startDate, endDate, bommelIds],
        // api-client orders params alphabetically: report(id, bommelId, endDate, startDate)
        queryFn: () =>
            apiService.orgService.report(groupId as number, bommelIds.length > 0 ? bommelIds : undefined, endDate || undefined, startDate || undefined),
        enabled: !!groupId,
    });
}

/** How many transactions currently carry a value for this group — used to warn before deletion. */
export function useCategoryGroupUsage(groupId: number | undefined) {
    return useQuery({
        queryKey: [...categoryGroupKeys.all, 'usage', groupId ?? 0],
        queryFn: () => apiService.orgService.usage(groupId as number),
        enabled: !!groupId,
    });
}

export function useCreateCategoryGroup() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (body: CategoryGroupCreateRequest) => apiService.orgService.categoryGroupsPOST(body),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: SETUP_PROGRESS_KEY });
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
            queryClient.invalidateQueries({ queryKey: ['transactions'] });
        },
    });
}

export function useUpdateCategoryGroup() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ id, body }: { id: number; body: CategoryGroupUpdateRequest }) => apiService.orgService.categoryGroupsPUT(id, body),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
            queryClient.invalidateQueries({ queryKey: ['transactions'] });
        },
    });
}

export function useDeleteCategoryGroup() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (id: number) => apiService.orgService.categoryGroupsDELETE(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: SETUP_PROGRESS_KEY });
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
            queryClient.invalidateQueries({ queryKey: ['transactions'] });
        },
    });
}

export function useAddCategoryGroupValues() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ id, values, parentId }: { id: number; values: string[]; parentId?: number }) =>
            apiService.orgService.valuesPOST(id, new CategoryGroupValueCreateRequest({ values, parentId })),
        onSuccess: (_res: CategoryGroupResponse) => {
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
        },
    });
}

export function useUpdateCategoryGroupValue() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ id, valueId, body }: { id: number; valueId: number; body: CategoryGroupValueUpdateRequest }) =>
            apiService.orgService.valuesPUT(id, valueId, body),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
        },
    });
}

export function useImportCategoryGroup() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: (body: CategoryGroupImportRequest) => apiService.orgService.importCategoryGroup(body),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: SETUP_PROGRESS_KEY });
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
            queryClient.invalidateQueries({ queryKey: ['transactions'] });
        },
    });
}

export function useDeleteCategoryGroupValue() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ id, valueId }: { id: number; valueId: number }) => apiService.orgService.valuesDELETE(id, valueId),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
        },
    });
}

/**
 * Presets a group with an extension rule, or releases it (then all of its categories become the organization's own).
 * Only for whoever may preset categories (MANAGE_CATEGORY_PRESETS).
 */
export function useSetCategoryGroupPreset() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ id, preset, extensionRule }: { id: number; preset: boolean; extensionRule?: ExtensionRule }) =>
            apiService.orgService.setCategoryGroupPreset(id, new CategoryGroupPresetRequest({ preset, extensionRule })),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
        },
    });
}

/** Marks a category of a preset group as preset (its parent with it) or releases it (its children with it). */
export function useSetCategoryGroupValuePreset() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ id, valueId, preset }: { id: number; valueId: number; preset: boolean }) =>
            apiService.orgService.setCategoryGroupValuePreset(id, valueId, new CategoryGroupValuePresetRequest({ preset })),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: categoryGroupKeys.all });
        },
    });
}
