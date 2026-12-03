import { Bommel } from '@hopps/api-client';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';

import { useToast } from '@/hooks/use-toast';
import apiService from '@/services/ApiService';
import bommelTreeService, { responsibleMemberReference } from '@/services/BommelTreeService';

export const bommelKeys = {
    all: ['bommels'] as const,
    lists: () => [...bommelKeys.all, 'list'] as const,
    listByOrg: (orgId: number) => [...bommelKeys.lists(), { orgId }] as const,
    listByRoot: (rootId: number) => [...bommelKeys.lists(), { rootId }] as const,
    details: () => [...bommelKeys.all, 'detail'] as const,
    detail: (id: number) => [...bommelKeys.details(), id] as const,
    root: (orgId: number) => [...bommelKeys.all, 'root', orgId] as const,
};

export function useRootBommel(organizationId: number | undefined) {
    return useQuery({
        queryKey: bommelKeys.root(organizationId ?? 0),
        queryFn: () => bommelTreeService.ensureRootBommelCreated(organizationId!),
        enabled: !!organizationId,
    });
}

export function useBommels(organizationId: number | undefined) {
    return useQuery({
        queryKey: bommelKeys.listByOrg(organizationId ?? 0),
        queryFn: () => bommelTreeService.getOrganizationBommels(organizationId!),
        enabled: !!organizationId,
    });
}

export function useBommelsByOrganization(organizationId: number | undefined) {
    return useQuery({
        queryKey: bommelKeys.listByOrg(organizationId ?? 0),
        queryFn: () => bommelTreeService.getOrganizationBommels(organizationId!),
        enabled: !!organizationId,
    });
}

export function useCreateBommel() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (data: { name: string; emoji?: string; parentId: number }) => apiService.orgService.bommelPOST(new Bommel(data)),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bommelKeys.lists() });
            showSuccess(t('bommel.saveName'));
        },
        onError: () => {
            showError(t('bommel.saveError'));
        },
    });
}

export function useUpdateBommel() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        // The update replaces every field: the caller passes the current responsible member, otherwise it is cleared.
        mutationFn: ({
            id,
            data: { responsibleMemberId, ...data },
        }: {
            id: number;
            data: { name?: string; emoji?: string; parentId?: number; responsibleMemberId: number | null | undefined };
        }) => apiService.orgService.bommelPUT(id, new Bommel({ ...data, responsibleMember: responsibleMemberReference(responsibleMemberId) })),
        onSuccess: (_, variables) => {
            queryClient.invalidateQueries({ queryKey: bommelKeys.lists() });
            queryClient.invalidateQueries({ queryKey: bommelKeys.detail(variables.id) });
            // Cards show the bommel name from the transaction/receipt/account responses.
            queryClient.invalidateQueries({ queryKey: ['transactions'] });
            queryClient.invalidateQueries({ queryKey: ['documents'] });
            queryClient.invalidateQueries({ queryKey: ['bankAccounts'] });
            showSuccess(t('bommel.saveName'));
        },
        onError: () => {
            showError(t('bommel.saveError'));
        },
    });
}

export function useDeleteBommel() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.bommelDELETE(id, undefined),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bommelKeys.lists() });
            // Deleting detaches the bommel from transactions, receipts and bank accounts and may reopen transactions.
            queryClient.invalidateQueries({ queryKey: ['transactions'] });
            queryClient.invalidateQueries({ queryKey: ['documents'] });
            queryClient.invalidateQueries({ queryKey: ['bankAccounts'] });
            showSuccess(t('bommel.deleteBommel'));
        },
        onError: () => {
            showError(t('bommel.saveError'));
        },
    });
}
