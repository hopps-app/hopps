import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { attachOrganization, verbandError } from './api';
import Dialog from './Dialog';
import OrganizationSearchField from './OrganizationSearchField';
import type { OrganizationRef } from './types';

type AttachOrganizationDialogProps = {
    verband: { slug: string; name: string };
    onClose: () => void;
    onAttached: () => void;
};

/**
 * Attaches an existing organization to the association. The organization is found by searching; only organizations
 * without an association are offered. Their owners become admins, as the association's managers act as owners there.
 */
export default function AttachOrganizationDialog({ verband, onClose, onAttached }: AttachOrganizationDialogProps) {
    const { t } = useTranslation();
    const [selected, setSelected] = useState<OrganizationRef | null>(null);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const handleSubmit = async () => {
        if (!selected) return;
        setBusy(true);
        setError(null);
        try {
            await attachOrganization(verband.slug, selected.id);
            onAttached();
        } catch (e) {
            console.error('Failed to attach organization:', e);
            setError(verbandError(e) === 'alreadyInVerband' ? t('verbaende.errors.alreadyInVerband') : t('verbaende.errors.failed'));
            setBusy(false);
        }
    };

    return (
        <Dialog
            title={t('verbaende.organizations.attachTitle')}
            text={t('verbaende.organizations.attachText', { name: verband.name })}
            busy={busy}
            error={error}
            submitLabel={busy ? t('verbaende.organizations.attaching') : t('verbaende.organizations.attach')}
            canSubmit={selected !== null}
            onSubmit={handleSubmit}
            onClose={onClose}
        >
            <OrganizationSearchField
                label={t('verbaende.organizations.organization')}
                selected={selected}
                onSelect={(organization) => {
                    setSelected(organization);
                    setError(null);
                }}
                disabled={busy}
            />
        </Dialog>
    );
}
