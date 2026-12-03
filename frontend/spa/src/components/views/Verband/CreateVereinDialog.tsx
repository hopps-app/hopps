import { OrganizationInput } from '@hopps/api-client';
import { Building2 } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { VerbandDialog, VerbandDialogError, VerbandDialogFooter } from './VerbandDialogLayout';

import { OrganizationFields } from '@/components/Forms/OrganizationFields/OrganizationFields';
import { useCreateVerbandVerein } from '@/hooks/queries/useVerband';
import { useToast } from '@/hooks/use-toast';
import { DEFAULT_ORGANIZATION_FIELDS, organizationFieldErrors, type OrganizationFieldValues } from '@/lib/organizationTypes';
import { createSlug } from '@/lib/slug';
import { getErrorStatus } from '@/utils/errorUtils';

/**
 * Creates an organization in the association, with the same details as creating one's own organization. The person
 * who creates it does not become a member: the association's managers act as its owners and invite its first admins.
 */
export function CreateVereinDialog({ verbandSlug, open, onClose }: { verbandSlug: string; open: boolean; onClose: () => void }) {
    const { t } = useTranslation();
    return (
        <VerbandDialog
            open={open}
            onClose={onClose}
            icon={<Building2 size={20} aria-hidden="true" />}
            title={t('verband.createVerein.title')}
            description={t('verband.createVerein.description')}
        >
            {/* Mounted only while the dialog is open, so every opening starts from a clean form. */}
            <CreateVereinForm verbandSlug={verbandSlug} onClose={onClose} />
        </VerbandDialog>
    );
}

function CreateVereinForm({ verbandSlug, onClose }: { verbandSlug: string; onClose: () => void }) {
    const { t } = useTranslation();
    const { toast } = useToast();
    const createVerein = useCreateVerbandVerein(verbandSlug);
    const [values, setValues] = useState<OrganizationFieldValues>(DEFAULT_ORGANIZATION_FIELDS);
    const [fieldErrors, setFieldErrors] = useState<ReturnType<typeof organizationFieldErrors>>({});
    const [error, setError] = useState<string | null>(null);

    const submit = async (event: React.FormEvent) => {
        event.preventDefault();
        const errors = organizationFieldErrors(values, t);
        setFieldErrors(errors);
        if (Object.keys(errors).length > 0 || createVerein.isPending) return;
        setError(null);
        const name = values.name.trim();
        try {
            await createVerein.mutateAsync(
                OrganizationInput.fromJS({
                    name,
                    slug: createSlug(name),
                    type: values.type,
                    // The backend derives the currency from the country.
                    country: values.country,
                    email: values.email.trim() || undefined,
                })
            );
        } catch (e) {
            console.error('Failed to create the organization:', e);
            // 409 = the slug made from the name is taken already.
            setError(t(getErrorStatus(e) === 409 ? 'organization.create.slugConflict' : 'verband.createVerein.error'));
            return;
        }
        toast({ title: t('verband.createVerein.success', { name }), variant: 'success' });
        onClose();
    };

    return (
        <form onSubmit={submit}>
            <fieldset disabled={createVerein.isPending} className="flex flex-col gap-[14px] px-6 py-5">
                <OrganizationFields
                    value={values}
                    errors={fieldErrors}
                    onChange={(next) => {
                        setValues(next);
                        setError(null);
                    }}
                />
                <VerbandDialogError message={error} />
            </fieldset>
            <VerbandDialogFooter submitLabel={t('verband.create')} submitting={createVerein.isPending} onCancel={onClose} />
        </form>
    );
}

export default CreateVereinDialog;
