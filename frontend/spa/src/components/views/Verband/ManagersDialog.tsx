import { zodResolver } from '@hookform/resolvers/zod';
import { NewManagerInput, type VerbandManagerResponse } from '@hopps/api-client';
import { Trash2, UserPlus, Users } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { z } from 'zod';

import { VerbandDialog, VerbandDialogError } from './VerbandDialogLayout';

import { LoadingState } from '@/components/common/LoadingState';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import TextField from '@/components/ui/TextField';
import { useAppointVerbandManager, useRemoveVerbandManager, useVerbandManagers } from '@/hooks/queries/useVerband';
import { useToast } from '@/hooks/use-toast';
import { allowLeavingPage } from '@/hooks/use-unsaved-changes-warning';
import { SUB_ASSOCIATIONS_ENABLED } from '@/lib/features';
import { useStore } from '@/store/store';
import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

type ManagerValues = { firstName: string; lastName: string; email: string };

const EMPTY_VALUES: ManagerValues = { firstName: '', lastName: '', email: '' };

function displayName(manager: VerbandManagerResponse): string {
    return [manager.firstName, manager.lastName].filter(Boolean).join(' ') || manager.email || '';
}

/** The code of a 409, e.g. ALREADY_MANAGER or LAST_MANAGER; undefined for anything else. */
function conflictCode(error: unknown): string | undefined {
    return getErrorStatus(error) === 409 ? getErrorBody(error)?.code : undefined;
}

/**
 * The managers of an association: who they are, how far their appointment got, appointing another one and removing
 * one. Appointing works like inviting a member: an existing hopps account is reused, and the answer is the same either
 * way. The last manager cannot leave; only the hopps team can remove them.
 */
export function ManagersDialog({ verbandSlug, verbandName, open, onClose }: { verbandSlug: string; verbandName: string; open: boolean; onClose: () => void }) {
    const { t } = useTranslation();
    return (
        <VerbandDialog
            open={open}
            onClose={onClose}
            icon={<Users size={20} aria-hidden="true" />}
            title={t('verband.managers.title')}
            description={t(SUB_ASSOCIATIONS_ENABLED ? 'verband.managers.description' : 'verband.managers.descriptionFlat', { name: verbandName })}
            className="max-w-[560px]"
        >
            {/* Mounted only while the dialog is open: the managers load then, and every opening starts from a clean form. */}
            <ManagersBody verbandSlug={verbandSlug} verbandName={verbandName} />
        </VerbandDialog>
    );
}

function ManagersBody({ verbandSlug, verbandName }: { verbandSlug: string; verbandName: string }) {
    const { t } = useTranslation();
    const { toast } = useToast();
    const currentUserEmail = useStore((state) => state.user?.email)?.toLowerCase();
    const { data: managers = [], isLoading } = useVerbandManagers(verbandSlug);
    const appoint = useAppointVerbandManager(verbandSlug);
    const remove = useRemoveVerbandManager(verbandSlug);
    const [appointError, setAppointError] = useState<string | null>(null);
    // Kept after the confirmation closes, so its text does not lose the name while it fades out.
    const [toRemove, setToRemove] = useState<VerbandManagerResponse | null>(null);
    const [confirmOpen, setConfirmOpen] = useState(false);

    const schema = useMemo(
        () =>
            z.object({
                firstName: z.string().trim().min(1, t('organization.details.users.add.firstNameRequired')),
                lastName: z.string().trim().min(1, t('organization.details.users.add.lastNameRequired')),
                email: z.string().trim().email(t('organization.details.users.add.emailInvalid')),
            }),
        [t]
    );

    const {
        register,
        handleSubmit,
        reset,
        formState: { errors, isSubmitting },
    } = useForm<ManagerValues>({ resolver: zodResolver(schema), defaultValues: EMPTY_VALUES });

    const submit = handleSubmit(async (values) => {
        setAppointError(null);
        try {
            await appoint.mutateAsync(
                NewManagerInput.fromJS({ firstName: values.firstName.trim(), lastName: values.lastName.trim(), email: values.email.trim() })
            );
        } catch (e) {
            console.error('Failed to appoint the manager:', e);
            const code = conflictCode(e);
            setAppointError(
                t(
                    code === 'ALREADY_MANAGER'
                        ? 'verband.managers.alreadyManager'
                        : code === 'INVITATION_CHANGED'
                          ? 'verband.managers.invitationChanged'
                          : 'verband.managers.appointError'
                )
            );
            return;
        }
        toast({ title: t('verband.managers.appointed', { name: `${values.firstName.trim()} ${values.lastName.trim()}` }), variant: 'success' });
        reset(EMPTY_VALUES);
    });

    const confirmRemove = async () => {
        const manager = toRemove;
        if (manager?.id == null) return;
        try {
            await remove.mutateAsync(manager.id);
        } catch (e) {
            console.error('Failed to remove the manager:', e);
            const lastManager = conflictCode(e) === 'LAST_MANAGER';
            toast({ title: t(lastManager ? 'verband.managers.lastManager' : 'verband.managers.removeError'), variant: 'error' });
            setConfirmOpen(false);
            return;
        }
        setConfirmOpen(false);
        // Whoever removed themselves may no longer see this association, nor the organizations below it: start anew, and
        // the app picks what is left. Compared by email: the manager's id is a member id, the signed-in user's id the
        // identity provider's, so the two cannot be compared.
        if (currentUserEmail && manager.email?.toLowerCase() === currentUserEmail) {
            allowLeavingPage();
            window.location.assign('/dashboard');
            return;
        }
        toast({ title: t('verband.managers.removed', { name: displayName(manager) }), variant: 'success' });
    };

    return (
        <>
            <div className="flex flex-col gap-5 px-6 py-5">
                {isLoading ? (
                    <LoadingState size="sm" className="py-4" />
                ) : (
                    <ul className="flex flex-col divide-y divide-[#E9E9EE] dark:divide-[var(--border-soft)]">
                        {managers.map((manager) => {
                            const name = displayName(manager);
                            return (
                                <li key={manager.id ?? manager.email} className="flex items-center gap-3 py-2.5 first:pt-0">
                                    <span className="flex min-w-0 flex-1 flex-col">
                                        <span className="truncate text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5]">{name}</span>
                                        <span className="truncate text-[13px] text-[#6B6B76] dark:text-[#A0A0AC]">{manager.email}</span>
                                    </span>
                                    <span className="flex-shrink-0 rounded-full bg-[#F1F1F4] px-2.5 py-1 text-[12px] font-bold text-[#6B6B76] dark:bg-[var(--surface-track)] dark:text-[#A0A0AC]">
                                        {t(`organization.details.users.status.${manager.status ?? 'NO_ACCESS'}`)}
                                    </span>
                                    <BaseButton
                                        type="button"
                                        variant="ghost"
                                        size="icon"
                                        onClick={() => {
                                            setToRemove(manager);
                                            setConfirmOpen(true);
                                        }}
                                        aria-label={t('verband.managers.removeButton', { name })}
                                        title={t('verband.managers.removeButton', { name })}
                                        className="h-8 w-8 flex-shrink-0 text-[#9A9AA3] hover:bg-[#FBE9E7] hover:text-[#B4342A] dark:text-[#7A7A86] dark:hover:bg-[#3A1D19] dark:hover:text-[#F0958A]"
                                    >
                                        <Trash2 size={16} aria-hidden="true" />
                                    </BaseButton>
                                </li>
                            );
                        })}
                    </ul>
                )}

                <form onSubmit={submit} className="flex flex-col gap-[14px] border-t border-[#E9E9EE] pt-4 dark:border-[var(--border-soft)]">
                    <span className="text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5]">{t('verband.managers.appointTitle')}</span>
                    <fieldset disabled={isSubmitting} className="flex flex-col gap-[14px]">
                        <div className="grid grid-cols-1 gap-[14px] sm:grid-cols-2">
                            <TextField
                                label={t('organization.details.users.add.firstName')}
                                error={errors.firstName?.message}
                                required
                                {...register('firstName')}
                            />
                            <TextField
                                label={t('organization.details.users.add.lastName')}
                                error={errors.lastName?.message}
                                required
                                {...register('lastName')}
                            />
                        </div>
                        <TextField label={t('organization.details.users.email')} error={errors.email?.message} required {...register('email')} />
                        <VerbandDialogError message={appointError} />
                        <div className="flex justify-end">
                            <button
                                type="submit"
                                className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] bg-[#9955CC] px-5 py-[10px] text-[14px] font-bold text-white shadow-[0_1px_2px_rgba(120,60,180,0.25)] transition-colors hover:bg-[#7E3FB4] dark:shadow-none dark:hover:bg-[#AE73DC] disabled:cursor-not-allowed disabled:opacity-50"
                            >
                                <UserPlus size={16} aria-hidden="true" />
                                {isSubmitting ? t('common.loading') : t('verband.managers.appoint')}
                            </button>
                        </div>
                    </fieldset>
                </form>
            </div>

            <ConfirmDialog
                open={confirmOpen}
                onOpenChange={(isOpen) => !isOpen && !remove.isPending && setConfirmOpen(false)}
                title={t('verband.managers.removeTitle')}
                description={t('verband.managers.removeDescription', { name: toRemove ? displayName(toRemove) : '', verband: verbandName })}
                confirmLabel={t('verband.managers.removeConfirm')}
                onConfirm={() => void confirmRemove()}
                destructive
                loading={remove.isPending}
            />
        </>
    );
}

export default ManagersDialog;
