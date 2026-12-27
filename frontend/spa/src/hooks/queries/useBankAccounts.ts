import {
    ApiException,
    BankAccountCreateRequest,
    BankAccountUpdateRequest,
    BankCsvSchemaCreateRequest,
    BankCsvSchemaUpdateRequest,
    BankCsvColumnMappingDto,
    AmountStrategy,
    BankFieldType,
    BankTransactionResponse,
    MatchAllocationResponse,
    MatchRequest,
    MatchAmountRequest,
    type BankAccountType,
    TransactionResponse,
} from '@hopps/api-client';
import { useQuery, useMutation, useQueryClient, keepPreviousData } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';

import { SETUP_PROGRESS_KEY } from '@/components/Dashboard/setupProgressKey';
import { documentKeys, showUploadError } from '@/hooks/queries/useDocuments';
import { transactionKeys, type SortDirection } from '@/hooks/queries/useTransactions';
import { useToast } from '@/hooks/use-toast';
import apiService from '@/services/ApiService';
import { getErrorBody, getUserFriendlyErrorMessage } from '@/utils/errorUtils';

// ─── Query Keys ─────────────────────────────────────────────────────────────

export const bankAccountKeys = {
    all: ['bankAccounts'] as const,
    lists: () => [...bankAccountKeys.all, 'list'] as const,
    list: (includeArchived?: boolean) => [...bankAccountKeys.lists(), { includeArchived }] as const,
    detail: (id: number) => [...bankAccountKeys.all, 'detail', id] as const,
};

export const bankSchemaKeys = {
    all: ['bankSchemas'] as const,
    lists: () => [...bankSchemaKeys.all, 'list'] as const,
    list: (includeArchived?: boolean) => [...bankSchemaKeys.lists(), { includeArchived }] as const,
    detail: (id: number) => [...bankSchemaKeys.all, 'detail', id] as const,
    templates: () => [...bankSchemaKeys.all, 'templates'] as const,
};

export const bankImportKeys = {
    all: ['bankImports'] as const,
    byAccount: (accountId: number) => [...bankImportKeys.all, 'account', accountId] as const,
    detail: (id: number) => [...bankImportKeys.all, 'detail', id] as const,
};

export type BankTransactionSortField = 'bookingDate' | 'amount' | 'counterpartyName';

/**
 * Free-text + column filters shared by the bank-transaction list feeds. All fields are strings (as typed into the
 * filter inputs); empty/undefined means "no filter". {@code minAmount}/{@code maxAmount} filter on the amount
 * magnitude and accept a comma or dot decimal separator (parsed backend-side).
 */
export interface BankTxFilter {
    search?: string;
    minAmount?: string;
    maxAmount?: string;
    dateFrom?: string;
    dateTo?: string;
    // Comma-separated account ids of the cross-account lists; left out for all accounts.
    accountIds?: string;
}

export const bankTransactionKeys = {
    all: ['bankTransactions'] as const,
    // Listing across the accounts in accountIds, all of them when it is omitted.
    list: (status?: string, page?: number, size?: number, sort?: BankTransactionSortField, direction?: SortDirection, filter?: BankTxFilter) =>
        [...bankTransactionKeys.all, 'list', { status, page, size, sort, direction, ...filter }] as const,
    // Aggregate totals + true (uncapped) count for a filter set.
    aggregate: (accountIds?: string, status?: string, filter?: BankTxFilter) =>
        [...bankTransactionKeys.all, 'aggregate', { status, ...filter, accountIds: accountIds ?? filter?.accountIds }] as const,
};

// ─── Bank Accounts ───────────────────────────────────────────────────────────

export function useBankAccounts(includeArchived?: boolean) {
    return useQuery({
        queryKey: bankAccountKeys.list(includeArchived),
        queryFn: () => apiService.orgService.bankaccountsAll(includeArchived),
    });
}

export function useBankAccount(id: number) {
    return useQuery({
        queryKey: bankAccountKeys.detail(id),
        queryFn: () => apiService.orgService.bankaccountsGET(id),
        enabled: !!id,
    });
}

export function useCreateBankAccount() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (data: IBankAccountCreateRequest) => apiService.orgService.bankaccountsPOST(new BankAccountCreateRequest(data)),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankAccountKeys.lists() });
            showSuccess(t('bankAccounts.toast.createSuccess'));
        },
        onError: (err) => {
            if (ApiException.isApiException(err) && err.status === 409) return;
            showError(t('bankAccounts.toast.createError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useUpdateBankAccount() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: ({ id, data }: { id: number; data: IBankAccountUpdateRequest }) =>
            apiService.orgService.bankaccountsPATCH(id, new BankAccountUpdateRequest(data)),
        onSuccess: (_, variables) => {
            queryClient.invalidateQueries({ queryKey: bankAccountKeys.lists() });
            queryClient.invalidateQueries({ queryKey: bankAccountKeys.detail(variables.id) });
            showSuccess(t('bankAccounts.toast.updateSuccess'));
        },
        onError: (err) => {
            if (ApiException.isApiException(err) && err.status === 409) return;
            showError(t('bankAccounts.toast.updateError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useArchiveBankAccount() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.bankaccountsDELETE(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankAccountKeys.lists() });
            showSuccess(t('bankAccounts.toast.archiveSuccess'));
        },
        onError: (err) => {
            const description = getErrorBody(err)?.code === 'ACCOUNT_HAS_LINKS' ? t('konten.accountActions.archiveBlocked') : getUserFriendlyErrorMessage(err);
            showError(t('bankAccounts.toast.archiveError'), { description });
        },
    });
}

// Deletes an unused account for good; the backend refuses one with imports or movements.
export function useDeleteBankAccount() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.permanent(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankAccountKeys.lists() });
            showSuccess(t('bankAccounts.toast.deleteSuccess'));
        },
        onError: (err) => {
            showError(t('bankAccounts.toast.deleteError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useRestoreBankAccount() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.restore2(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankAccountKeys.lists() });
            showSuccess(t('bankAccounts.toast.restoreSuccess'));
        },
        onError: (err) => {
            const description = getErrorBody(err)?.code === 'IBAN_IN_USE' ? t('konten.accountActions.restoreIbanInUse') : getUserFriendlyErrorMessage(err);
            showError(t('bankAccounts.toast.restoreError'), { description });
        },
    });
}

// ─── Bank Schemas ─────────────────────────────────────────────────────────────

export function useBankSchemas(includeArchived?: boolean) {
    return useQuery({
        queryKey: bankSchemaKeys.list(includeArchived),
        queryFn: () => apiService.orgService.bankSchemasAll(includeArchived),
    });
}

export function useBankSchemaTemplates() {
    return useQuery({
        queryKey: bankSchemaKeys.templates(),
        queryFn: () => apiService.orgService.templates(),
    });
}

export function useCreateBankSchema() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: ({ data, fromTemplate }: { data: IBankSchemaCreateRequest; fromTemplate?: string }) =>
            apiService.orgService.bankSchemasPOST(
                fromTemplate,
                new BankCsvSchemaCreateRequest({
                    ...data,
                    columnMappings: data.columnMappings.map((m) => new BankCsvColumnMappingDto(m)),
                })
            ),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankSchemaKeys.lists() });
            showSuccess(t('bankSchema.toast.createSuccess'));
        },
        onError: (err) => {
            showError(t('bankSchema.toast.createError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useUpdateBankSchema() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: ({ id, data }: { id: number; data: IBankSchemaUpdateRequest }) =>
            apiService.orgService.bankSchemasPATCH(
                id,
                new BankCsvSchemaUpdateRequest({
                    ...data,
                    columnMappings: data.columnMappings?.map((m) => new BankCsvColumnMappingDto(m)),
                })
            ),
        onSuccess: (_, variables) => {
            queryClient.invalidateQueries({ queryKey: bankSchemaKeys.lists() });
            queryClient.invalidateQueries({ queryKey: bankSchemaKeys.detail(variables.id) });
            showSuccess(t('bankSchema.toast.updateSuccess'));
        },
        onError: (err) => {
            showError(t('bankSchema.toast.updateError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useDeleteBankSchema() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.bankSchemasDELETE(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankSchemaKeys.lists() });
            showSuccess(t('bankSchema.toast.deleteSuccess'));
        },
        onError: (err) => {
            showError(t('bankSchema.toast.deleteError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useArchiveBankSchema() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.archive(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankSchemaKeys.lists() });
            showSuccess(t('bankSchema.toast.archiveSuccess'));
        },
        onError: (err) => {
            showError(t('bankSchema.toast.archiveError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useRestoreBankSchema() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: (id: number) => apiService.orgService.restore(id),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankSchemaKeys.lists() });
            showSuccess(t('bankSchema.toast.restoreSuccess'));
        },
        onError: (err) => {
            showError(t('bankSchema.toast.restoreError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

// ─── Bank Imports ─────────────────────────────────────────────────────────────

export function useBankImports(accountId: number) {
    return useQuery({
        queryKey: bankImportKeys.byAccount(accountId),
        queryFn: () => apiService.orgService.importsAll(accountId, undefined),
        enabled: !!accountId,
    });
}

export function useBankImport(id: number | null) {
    return useQuery({
        queryKey: bankImportKeys.detail(id ?? 0),
        queryFn: () => apiService.orgService.importsGET(id!),
        enabled: id !== null && id > 0,
        refetchInterval: (query) => {
            const status = query.state.data?.status;
            if (status === 'COMPLETED' || status === 'PARTIAL' || status === 'FAILED') return false;
            return 1000;
        },
    });
}

export function useStartImport() {
    const queryClient = useQueryClient();

    return useMutation({
        meta: { errorMessage: 'bankImport.toast.startError' },
        mutationFn: ({ accountId, file, schemaId, includePending }: { accountId: number; file: File; schemaId?: number; includePending?: boolean }) =>
            apiService.orgService.importsPOST(accountId, includePending, schemaId, { data: file, fileName: file.name }),
        onSuccess: (_, variables) => {
            queryClient.invalidateQueries({ queryKey: SETUP_PROGRESS_KEY });
            queryClient.invalidateQueries({ queryKey: bankImportKeys.byAccount(variables.accountId) });
        },
    });
}

export function useRollbackImport() {
    const queryClient = useQueryClient();
    const { showSuccess, showError } = useToast();
    const { t } = useTranslation();

    return useMutation({
        mutationFn: ({ importId, accountId }: { importId: number; accountId: number }) =>
            apiService.orgService.importsDELETE(importId).then(() => ({ accountId })),
        onSuccess: ({ accountId }) => {
            queryClient.invalidateQueries({ queryKey: SETUP_PROGRESS_KEY });
            queryClient.invalidateQueries({ queryKey: bankImportKeys.byAccount(accountId) });
            // The rollback deletes the import's bank transactions and their matches, so every list that shows them
            // goes stale: the reconciliation feeds, the account balances (computed from the transactions) and the
            // bookkeeping transactions whose coverage was provided by the removed matches.
            for (const queryKey of [bankTransactionKeys.all, bankAccountKeys.all, transactionKeys.all]) {
                // refetch what is on screen right now...
                queryClient.invalidateQueries({ queryKey, refetchType: 'active' });
                // drop the cache of everything that is not
                queryClient.removeQueries({ queryKey, type: 'inactive' });
            }
            showSuccess(t('bankImport.toast.rollbackSuccess'));
        },
        onError: (err) => {
            showError(t('bankImport.toast.rollbackError'), { description: getUserFriendlyErrorMessage(err) });
        },
    });
}

export function useCsvPreview() {
    return useMutation({
        meta: { silent: true },
        mutationFn: ({ accountId, file }: { accountId: number; file: File }) => apiService.orgService.preview(accountId, { data: file, fileName: file.name }),
    });
}

/**
 * Uploads a receipt for an unmatched bank transaction. The backend creates a DRAFT transaction pre-filled from the bank
 * movement (counterparty, amount, purpose), links the receipt to it and matches it to the bank transaction. Returns the
 * created document so the caller can open it for review.
 */
export function useCreateReceiptForBankTransaction() {
    const queryClient = useQueryClient();
    return useMutation({
        mutationFn: ({ bankTxId, file }: { bankTxId: number; file: File }) =>
            apiService.orgService.receipt(bankTxId, true, { data: file, fileName: file.name }),
        // Returned so the mutation resolves only once the new link is refetched; the drawer then shows it right away
        // instead of briefly falling back to its empty state.
        onSuccess: () =>
            Promise.all([
                queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all }),
                queryClient.invalidateQueries({ queryKey: documentKeys.all }),
                queryClient.invalidateQueries({ queryKey: transactionKeys.all }),
            ]),
        onError: showUploadError,
    });
}

/** Everything a Pleo import changes: movements, balances, bookings, receipts and the import history. */
function invalidateAfterPleoImport(queryClient: ReturnType<typeof useQueryClient>, accountId: number) {
    return Promise.all([
        queryClient.invalidateQueries({ queryKey: SETUP_PROGRESS_KEY }),
        queryClient.invalidateQueries({ queryKey: bankImportKeys.byAccount(accountId) }),
        queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all }),
        queryClient.invalidateQueries({ queryKey: bankAccountKeys.all }),
        queryClient.invalidateQueries({ queryKey: transactionKeys.all }),
        queryClient.invalidateQueries({ queryKey: documentKeys.all }),
    ]);
}

/**
 * Imports a Pleo expense export: each expense becomes a movement with a linked draft booking, its category taken into
 * the chosen group. The dialog reports errors itself.
 */
export function useImportPleoExport() {
    const queryClient = useQueryClient();
    return useMutation({
        meta: { silent: true },
        mutationFn: ({ accountId, file, categoryGroupId }: { accountId: number; file: File; categoryGroupId?: number }) =>
            apiService.orgService.importPleoExport(accountId, categoryGroupId, { data: file, fileName: file.name }),
        onSuccess: (_, variables) => invalidateAfterPleoImport(queryClient, variables.accountId),
    });
}

/** Attaches receipt files (or ZIPs of them) to the imported Pleo expenses by their receipt number; several files of one expense become one PDF. */
export function useAttachPleoReceipts() {
    const queryClient = useQueryClient();
    return useMutation({
        meta: { silent: true },
        mutationFn: ({ accountId, files }: { accountId: number; files: File[] }) =>
            apiService.orgService.attachPleoReceipts(
                accountId,
                files.map((file) => ({ data: file, fileName: file.name }))
            ),
        onSuccess: (_, variables) => invalidateAfterPleoImport(queryClient, variables.accountId),
    });
}

export function useSuggestSchema(accountId: number, headerColumns: string[] | null) {
    return useQuery({
        queryKey: ['suggestSchema', accountId, headerColumns],
        queryFn: () => apiService.orgService.suggestSchema(accountId, headerColumns!.join(',')),
        enabled: headerColumns != null && headerColumns.length > 0,
        staleTime: Infinity,
    });
}

// ─── Bank Transactions ────────────────────────────────────────────────────────

export function useBankTransaction(id: number | null) {
    const queryClient = useQueryClient();
    return useQuery({
        queryKey: [...bankTransactionKeys.all, 'detail', id],
        queryFn: () => apiService.orgService.bankTransactions(id!),
        enabled: id !== null && id > 0,
        // The row clicked in a list is already loaded, so its drawer can open right away.
        placeholderData: () =>
            queryClient
                .getQueriesData<BankTransactionResponse[]>({ queryKey: bankTransactionKeys.all })
                .flatMap(([, rows]) => (Array.isArray(rows) ? rows : []))
                .find((row) => row.id === id),
    });
}

interface AddMatchVariables {
    bankTxId: number;
    transactionId: number;
    amount?: number;
    /** The transaction and the amount it will use, to show the link before the backend has answered. */
    optimistic?: { tx: TransactionResponse; amount: number };
}

export function useAddBankTransactionMatch() {
    const queryClient = useQueryClient();
    return useMutation({
        meta: { errorMessage: 'bankMatch.toast.linkError' },
        // `amount` is the portion of the bank movement used for this transaction (the allocation). Omit it for the full
        // amount; pass a value to split a collective transfer across several transactions.
        mutationFn: ({ bankTxId, transactionId, amount }: AddMatchVariables) =>
            apiService.orgService.matchesPOST(bankTxId, new MatchRequest({ transactionId, amount })),
        // With `optimistic` the link shows right away, in one step with the summary, instead of a server round trip later
        // for the link and another for its transaction. The refetch below replaces it; a failed link is taken back.
        onMutate: async ({ bankTxId, transactionId, optimistic }) => {
            if (!optimistic) return undefined;
            const queryKey = [...bankTransactionKeys.all, 'matches', bankTxId];
            await queryClient.cancelQueries({ queryKey });
            const previous = queryClient.getQueryData<MatchAllocationResponse[]>(queryKey);
            queryClient.setQueryData<TransactionResponse>(transactionKeys.detail(transactionId), (cached) => cached ?? optimistic.tx);
            queryClient.setQueryData<MatchAllocationResponse[]>(queryKey, (cached = []) => [
                ...cached,
                new MatchAllocationResponse({ transactionId, amount: optimistic.amount }),
            ]);
            return { queryKey, previous };
        },
        onError: (_, __, context) => {
            if (context) queryClient.setQueryData(context.queryKey, context.previous);
        },
        onSettled: (_, __, vars) => {
            queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all });
            queryClient.invalidateQueries({ queryKey: [...bankTransactionKeys.all, 'detail', vars.bankTxId] });
            // Matching may fill an empty transaction amount from the bank movement — refresh transactions too.
            queryClient.invalidateQueries({ queryKey: transactionKeys.all });
        },
    });
}

// Updates how much of a bank movement is used for one linked transaction (the allocation). Used to disentangle a
// collective transfer after the fact.
export function useUpdateBankTransactionMatchAmount() {
    const queryClient = useQueryClient();
    return useMutation({
        meta: { errorMessage: 'bankMatch.toast.amountError' },
        mutationFn: ({ bankTxId, transactionId, amount }: { bankTxId: number; transactionId: number; amount: number }) =>
            apiService.orgService.matchesPATCH(bankTxId, transactionId, new MatchAmountRequest({ amount })),
        onSuccess: (_, vars) => {
            queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all });
            queryClient.invalidateQueries({ queryKey: [...bankTransactionKeys.all, 'detail', vars.bankTxId] });
            queryClient.invalidateQueries({ queryKey: transactionKeys.all });
        },
    });
}

// The per-transaction allocations of a bank transaction — how much of the movement each linked transaction consumed.
export function useBankTransactionMatches(bankTxId: number | null) {
    return useQuery({
        queryKey: [...bankTransactionKeys.all, 'matches', bankTxId],
        queryFn: () => apiService.orgService.matchesAll(bankTxId!),
        enabled: bankTxId !== null && bankTxId > 0,
    });
}

export function useRemoveBankTransactionMatch() {
    const queryClient = useQueryClient();
    return useMutation({
        meta: { errorMessage: 'bankMatch.toast.unlinkError' },
        mutationFn: ({ bankTxId, transactionId }: { bankTxId: number; transactionId: number }) => apiService.orgService.matchesDELETE(bankTxId, transactionId),
        // Like linking: the link goes right away, in one step with the summary; a failed unlink brings it back.
        onMutate: async ({ bankTxId, transactionId }) => {
            const queryKey = [...bankTransactionKeys.all, 'matches', bankTxId];
            await queryClient.cancelQueries({ queryKey });
            const previous = queryClient.getQueryData<MatchAllocationResponse[]>(queryKey);
            queryClient.setQueryData<MatchAllocationResponse[]>(queryKey, (cached) => cached?.filter((m) => m.transactionId !== transactionId));
            return { queryKey, previous };
        },
        onError: (_, __, context) => {
            if (context) queryClient.setQueryData(context.queryKey, context.previous);
        },
        onSettled: (_, __, vars) => {
            queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all });
            queryClient.invalidateQueries({ queryKey: [...bankTransactionKeys.all, 'detail', vars.bankTxId] });
            queryClient.invalidateQueries({ queryKey: transactionKeys.all });
        },
    });
}

export function useIgnoreBankTransaction() {
    const queryClient = useQueryClient();
    return useMutation({
        meta: { errorMessage: 'bankMatch.toast.ignoreError' },
        mutationFn: (bankTxId: number) => apiService.orgService.ignorePOST(bankTxId),
        onSuccess: () => {
            queryClient.invalidateQueries({ queryKey: bankTransactionKeys.all });
        },
    });
}

/**
 * Bank transaction listing with server-side paging, across the accounts in {@code filter.accountIds} or all of them
 * when it is left out.
 */
export function useAllBankTransactions(
    status: string | undefined,
    page = 0,
    size = 25,
    sort: BankTransactionSortField = 'bookingDate',
    direction: SortDirection = 'desc',
    filter: BankTxFilter = {}
) {
    return useQuery({
        queryKey: bankTransactionKeys.list(status, page, size, sort, direction, filter),
        queryFn: () =>
            apiService.orgService.bankTransactionsAll(
                filter.accountIds, // omitted → all accounts
                filter.dateFrom || undefined,
                filter.dateTo || undefined,
                direction,
                filter.maxAmount || undefined,
                filter.minAmount || undefined,
                page,
                filter.search || undefined,
                size,
                sort,
                status
            ),
        // Keep the previous page/filter results visible while the changed query refetches, so the list (and the search box
        // above it) never blanks out into the loading state between keystrokes.
        placeholderData: keepPreviousData,
    });
}

/**
 * Aggregate totals and the true (uncapped) transaction count for a filter set. Pass a single account id via
 * {@code accountIds} for per-account figures, or omit it for the whole organization.
 */
export function useBankTransactionAggregate(accountIds?: string, status?: string, enabled = true, filter: BankTxFilter = {}) {
    return useQuery({
        queryKey: bankTransactionKeys.aggregate(accountIds, status, filter),
        queryFn: () =>
            apiService.orgService.aggregate(
                accountIds ?? filter.accountIds,
                filter.dateFrom || undefined,
                filter.dateTo || undefined,
                filter.maxAmount || undefined,
                filter.minAmount || undefined,
                filter.search || undefined,
                status
            ),
        enabled,
        // Keep the previous counts/totals during a filter change so the badges don't reset the surrounding view into
        // its loading state (which would unmount the search box) while typing.
        placeholderData: keepPreviousData,
    });
}

// Bank transactions currently linked (matched) to a given hopps transaction — the reverse direction of the N:M mapping,
// served directly by the backend so the link is visible from the transaction side too.
export function useBankTransactionsForTransaction(transactionId: number | null | undefined) {
    return useQuery({
        queryKey: [...bankTransactionKeys.all, 'forTransaction', transactionId],
        queryFn: () => apiService.orgService.forTransaction(transactionId!),
        enabled: !!transactionId,
    });
}

// Searchable list of bank transactions to pick from when linking manually.
// Returns transactions whose amount is not yet fully covered — i.e. UNMATCHED and PARTIALLY_MATCHED.
// A bank transaction only drops out of this list once it is FULLY_MATCHED (or ignored).
export function useBankTransactionSearch(search: string, enabled: boolean) {
    return useQuery({
        queryKey: [...bankTransactionKeys.all, 'search', search],
        queryFn: () =>
            apiService.orgService.bankTransactionsAll(
                undefined, // accountIds
                undefined, // dateFrom
                undefined, // dateTo
                undefined, // direction
                undefined, // maxAmount
                undefined, // minAmount
                0, // page
                search || undefined,
                25, // size
                undefined, // sort
                'UNMATCHED,PARTIALLY_MATCHED' // status
            ),
        enabled,
    });
}

// ─── Local Types ──────────────────────────────────────────────────────────────

export interface IBankAccountCreateRequest {
    name: string;
    /** BANK when left out. */
    accountType?: BankAccountType;
    /** Optional; a PayPal account has none, and a Pleo card account usually none. */
    iban?: string;
    /** Required for a PayPal account, which has no IBAN. */
    paypalEmail?: string;
    bic?: string;
    bankName?: string;
    accountHolder?: string;
    currency?: string;
    openingBalance?: number;
    openingBalanceDate?: Date;
    description?: string;
    color?: string;
    defaultSchemaId?: number;
    bommelId?: number;
}

export interface IBankAccountUpdateRequest {
    name?: string;
    iban?: string;
    paypalEmail?: string;
    bic?: string;
    bankName?: string;
    accountHolder?: string;
    currency?: string;
    openingBalance?: number;
    openingBalanceDate?: Date;
    description?: string;
    color?: string;
    defaultSchemaId?: number;
    bommelId?: number;
}

export interface IBankSchemaColumnMapping {
    targetField: BankFieldType;
    sourceColumnIndex?: number;
    sourceColumnName?: string;
    transform?: string;
}

export interface IBankSchemaCreateRequest {
    name: string;
    bankIdentifier?: string;
    delimiter?: string;
    quoteChar?: string;
    encoding?: string;
    skipLines?: number;
    hasHeader?: boolean;
    dateFormat?: string;
    decimalSeparator?: string;
    thousandSeparator?: string;
    amountStrategy: AmountStrategy;
    amountTypePositiveValues?: string[];
    columnMappings: IBankSchemaColumnMapping[];
}

export interface IBankSchemaUpdateRequest {
    name?: string;
    bankIdentifier?: string;
    delimiter?: string;
    quoteChar?: string;
    encoding?: string;
    skipLines?: number;
    hasHeader?: boolean;
    dateFormat?: string;
    decimalSeparator?: string;
    thousandSeparator?: string;
    amountStrategy?: AmountStrategy;
    amountTypePositiveValues?: string[];
    columnMappings?: IBankSchemaColumnMapping[];
}
