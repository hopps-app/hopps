import { ReimburseRequest, ReimbursementPayeeRequest, ReimbursementResponse, RejectReimbursementRequest } from '@hopps/api-client';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { documentKeys } from '@/hooks/queries/useDocuments';
import apiService from '@/services/ApiService';

export const reimbursementKeys = {
    all: ['reimbursements'] as const,
    list: () => [...reimbursementKeys.all, 'list'] as const,
};

/** All reimbursements (Auslagen) of the organization, newest first; filtered by status on the page. */
export function useReimbursements(enabled = true) {
    return useQuery({
        queryKey: reimbursementKeys.list(),
        queryFn: () => apiService.orgService.listReimbursements(undefined),
        enabled,
    });
}

/** Open reimbursements the current member may decide on: the badge next to the menu item. */
export function useOpenReimbursementsToDecide(enabled = true): number {
    const { data } = useReimbursements(enabled);
    return data?.filter((r) => r.status === 'OPEN' && r.canDecide).length ?? 0;
}

function useReimbursementMutation<T>(mutationFn: (variables: T) => Promise<ReimbursementResponse>) {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn,
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: reimbursementKeys.all });
            queryClient.invalidateQueries({ queryKey: documentKeys.all });
        },
    });
}

export function useReimburse() {
    return useReimbursementMutation(({ documentId, reimbursedOn }: { documentId: number; reimbursedOn?: string }) =>
        apiService.orgService.reimburse(documentId, new ReimburseRequest({ reimbursedOn }))
    );
}

export function useRejectReimbursement() {
    return useReimbursementMutation(({ documentId, reason }: { documentId: number; reason: string }) =>
        apiService.orgService.rejectReimbursement(documentId, new RejectReimbursementRequest({ reason }))
    );
}

export function useReopenReimbursement() {
    return useReimbursementMutation((documentId: number) => apiService.orgService.reopenReimbursement(documentId));
}

export function useUpdateReimbursementPayee() {
    return useReimbursementMutation(({ documentId, payeeName, iban, email }: { documentId: number; payeeName?: string; iban?: string; email?: string }) =>
        apiService.orgService.updateReimbursementPayee(documentId, new ReimbursementPayeeRequest({ payeeName, iban, email }))
    );
}
