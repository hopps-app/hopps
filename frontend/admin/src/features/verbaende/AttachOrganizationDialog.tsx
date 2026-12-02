import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { attachOrganization, verbandError } from './api';
import Dialog, { Field } from './Dialog';

import { fetchOrganizations } from '@/features/organizations/api';
import type { AdminOrganizationRow } from '@/features/organizations/types';

type AttachOrganizationDialogProps = {
    verband: { slug: string; name: string };
    onClose: () => void;
    onAttached: () => void;
};

/**
 * Attaches an existing organization to the association. Only organizations without an association are offered; their
 * owners become admins, as the association's managers act as owners there.
 */
export default function AttachOrganizationDialog({ verband, onClose, onAttached }: AttachOrganizationDialogProps) {
    const { t } = useTranslation();
    const [organizations, setOrganizations] = useState<AdminOrganizationRow[] | null>(null);
    const [selected, setSelected] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        fetchOrganizations()
            .then((page) => {
                if (cancelled) return;
                setOrganizations(page.rows.filter((row) => row.verbandSlug === null).sort((a, b) => a.name.localeCompare(b.name)));
            })
            .catch((e) => {
                console.error('Failed to load organizations:', e);
                if (!cancelled) setError(t('verbaende.errors.loadOrganizations'));
            });
        return () => {
            cancelled = true;
        };
    }, [t]);

    const handleSubmit = async () => {
        setBusy(true);
        setError(null);
        try {
            await attachOrganization(verband.slug, Number(selected));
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
            canSubmit={selected !== ''}
            onSubmit={handleSubmit}
            onClose={onClose}
        >
            <Field label={t('verbaende.organizations.organization')}>
                <select className="input" value={selected} autoFocus disabled={busy || organizations === null} onChange={(e) => setSelected(e.target.value)}>
                    <option value="">{organizations === null ? t('common.loading') : t('verbaende.organizations.choose')}</option>
                    {(organizations ?? []).map((o) => (
                        <option key={o.id} value={o.id}>
                            {o.name} ({o.slug})
                        </option>
                    ))}
                </select>
            </Field>
            {organizations?.length === 0 && <p className="text-[13px] text-ink-2">{t('verbaende.organizations.noneFree')}</p>}
        </Dialog>
    );
}
