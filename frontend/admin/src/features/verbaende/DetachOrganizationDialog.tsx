import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { detachOrganization, fetchOwnerCandidates, verbandError } from './api';
import Dialog, { Field } from './Dialog';
import type { OwnerCandidate, VerbandOrganization } from './types';

type DetachOrganizationDialogProps = {
    verband: { slug: string; name: string };
    organization: VerbandOrganization;
    onClose: () => void;
    onDetached: () => void;
};

/**
 * Detaches an organization from the association. Without the association's managers it needs an owner of its own, so
 * one of its members has to be chosen; an organization without members cannot leave.
 */
export default function DetachOrganizationDialog({ verband, organization, onClose, onDetached }: DetachOrganizationDialogProps) {
    const { t } = useTranslation();
    const [candidates, setCandidates] = useState<OwnerCandidate[] | null>(null);
    const [owner, setOwner] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        fetchOwnerCandidates(organization.id)
            .then((members) => !cancelled && setCandidates(members.sort((a, b) => a.name.localeCompare(b.name))))
            .catch((e) => {
                console.error('Failed to load members:', e);
                if (!cancelled) setError(t('verbaende.errors.loadMembers'));
            });
        return () => {
            cancelled = true;
        };
    }, [organization.id, t]);

    const handleSubmit = async () => {
        setBusy(true);
        setError(null);
        try {
            await detachOrganization(verband.slug, organization.id, Number(owner));
            onDetached();
        } catch (e) {
            console.error('Failed to detach organization:', e);
            setError(verbandError(e) === 'invalid' ? t('verbaende.errors.notAMember') : t('verbaende.errors.failed'));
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
            <Field label={t('verbaende.organizations.newOwner')}>
                <select className="input" value={owner} autoFocus disabled={busy || candidates === null} onChange={(e) => setOwner(e.target.value)}>
                    <option value="">{candidates === null ? t('common.loading') : t('verbaende.organizations.chooseOwner')}</option>
                    {(candidates ?? []).map((c) => (
                        <option key={c.id} value={c.id}>
                            {c.name ? `${c.name} (${c.email})` : c.email}
                        </option>
                    ))}
                </select>
            </Field>
            {candidates?.length === 0 && <p className="text-[13px] text-neg-ink">{t('verbaende.organizations.noMembers')}</p>}
        </Dialog>
    );
}
