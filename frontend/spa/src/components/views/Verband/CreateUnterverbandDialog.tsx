import { zodResolver } from '@hookform/resolvers/zod';
import { NewVerbandInput } from '@hopps/api-client';
import { Network } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { z } from 'zod';

import { VerbandDialog, VerbandDialogError, VerbandDialogFooter } from './VerbandDialogLayout';

import TextField from '@/components/ui/TextField';
import { useCreateUnterverband } from '@/hooks/queries/useVerband';
import { useToast } from '@/hooks/use-toast';
import { createSlug } from '@/lib/slug';
import { getErrorStatus } from '@/utils/errorUtils';

/** Creates an association below this one. Nobody is appointed for it: the managers of this association manage it too. */
export function CreateUnterverbandDialog({ verbandSlug, open, onClose }: { verbandSlug: string; open: boolean; onClose: () => void }) {
    const { t } = useTranslation();
    return (
        <VerbandDialog
            open={open}
            onClose={onClose}
            icon={<Network size={20} aria-hidden="true" />}
            title={t('verband.createUnterverband.title')}
            description={t('verband.createUnterverband.description')}
        >
            {/* Mounted only while the dialog is open, so every opening starts from a clean form. */}
            <CreateUnterverbandForm verbandSlug={verbandSlug} onClose={onClose} />
        </VerbandDialog>
    );
}

function CreateUnterverbandForm({ verbandSlug, onClose }: { verbandSlug: string; onClose: () => void }) {
    const { t } = useTranslation();
    const { toast } = useToast();
    const createUnterverband = useCreateUnterverband(verbandSlug);
    const [error, setError] = useState<string | null>(null);

    const schema = useMemo(
        () =>
            z.object({
                // The slug is made from the name, so it needs at least one letter or digit.
                name: z
                    .string()
                    .trim()
                    .min(1, t('verband.createUnterverband.nameRequired'))
                    .max(255)
                    .refine((name) => createSlug(name) !== '', t('verband.createUnterverband.nameInvalid')),
            }),
        [t]
    );

    const {
        register,
        handleSubmit,
        formState: { errors, isSubmitting },
    } = useForm<{ name: string }>({ resolver: zodResolver(schema), defaultValues: { name: '' } });

    const submit = handleSubmit(async ({ name }) => {
        setError(null);
        const trimmed = name.trim();
        try {
            await createUnterverband.mutateAsync(NewVerbandInput.fromJS({ name: trimmed, slug: createSlug(trimmed) }));
        } catch (e) {
            console.error('Failed to create the sub-association:', e);
            // 409: the slug made from the name is taken; 400: it cannot be used (a reserved word such as "mine").
            const status = getErrorStatus(e);
            setError(
                t(
                    status === 409
                        ? 'verband.createUnterverband.slugConflict'
                        : status === 400
                          ? 'verband.createUnterverband.nameInvalid'
                          : 'verband.createUnterverband.error'
                )
            );
            return;
        }
        toast({ title: t('verband.createUnterverband.success', { name: trimmed }), variant: 'success' });
        onClose();
    });

    return (
        <form onSubmit={submit}>
            <fieldset disabled={isSubmitting} className="flex flex-col gap-[14px] px-6 py-5">
                <TextField label={t('verband.createUnterverband.name')} error={errors.name?.message} required {...register('name')} />
                <VerbandDialogError message={error} />
            </fieldset>
            <VerbandDialogFooter submitLabel={t('verband.create')} submitting={isSubmitting} onCancel={onClose} />
        </form>
    );
}

export default CreateUnterverbandDialog;
