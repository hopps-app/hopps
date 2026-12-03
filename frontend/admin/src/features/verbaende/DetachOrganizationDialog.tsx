import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { detachOrganization, verbandError } from './api';
import Dialog, { Field } from './Dialog';
import type { VerbandOrganization } from './types';

type DetachOrganizationDialogProps = {
    verband: { slug: string; name: string };
    organization: VerbandOrganization;
    onClose: () => void;
    onDetached: () => void;
};

/**
 * Detaches an organization from the association. Without the association's managers it needs an owner of its own, so
 * one of its active members has to be chosen; someone whose invitation is still pending could not act as the only
 * owner. An organization without active members cannot leave.
 */
export default function DetachOrganizationDialog({ verband, organization, onClose, onDetached }: DetachOrganizationDialogProps) {
    const { t } = useTranslation();
    const candidates = organization.ownerCandidates;
    const [owner, setOwner] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const handleSubmit = async () => {
        setBusy(true);
        setError(null);
        try {
            await detachOrganization(verband.slug, organization.id, Number(owner));
            onDetached();
        } catch (e) {
            console.error('Failed to detach organization:', e);
            const reason = verbandError(e);
            setError(
                reason === 'ownerNotActive'
                    ? t('verbaende.errors.ownerNotActive')
                    : reason === 'invalid'
                      ? t('verbaende.errors.notAMember')
                      : reason === 'notFound'
                        ? t('verbaende.errors.alreadyDetached')
                        : t('verbaende.errors.failed')
            );
            setBusy(false);
        }
    };

    return (
        <Dialog
            title={t('verbaende.organizations.detachTitle')}
            text={t('verbaende.organizations.detachText', { organization: organization.name, verband: verband.name })}
            busy={busy}
            error={error}
            submitLabel={busy ? t('verbaende.organizations.detaching') : t('verbaende.organizations.detach')}
            canSubmit={owner !== ''}
            onSubmit={handleSubmit}
            onClose={onClose}
        >
            <Field label={t('verbaende.organizations.newOwner')} hint={t('verbaende.organizations.newOwnerHint')}>
                <select className="input" value={owner} autoFocus disabled={busy || candidates.length === 0} onChange={(e) => setOwner(e.target.value)}>
                    <option value="">{t('verbaende.organizations.chooseOwner')}</option>
                    {candidates.map((c) => (
                        <option key={c.id} value={c.id}>
                            {c.name ? `${c.name} (${c.email})` : c.email}
                        </option>
                    ))}
                </select>
            </Field>
            {candidates.length === 0 && <p className="text-[13px] text-neg-ink">{t('verbaende.organizations.noMembers')}</p>}
        </Dialog>
    );
}
