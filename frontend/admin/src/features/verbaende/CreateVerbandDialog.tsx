import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { createVerband, isValidSlug, slugFromName, verbandError } from './api';
import Dialog, { Field } from './Dialog';
import { SUB_ASSOCIATIONS_ENABLED } from './features';
import type { VerbandRow } from './types';

type CreateVerbandDialogProps = {
    /** The associations that can be the new one's parent. */
    verbaende: VerbandRow[];
    /** Preselected parent, e.g. when creating a sub-association from an association's page. */
    parentSlug?: string | null;
    onClose: () => void;
    onCreated: (slug: string) => void;
};

/** Creates an association: name, slug (suggested from the name until edited) and, optionally, the association above. */
export default function CreateVerbandDialog({ verbaende, parentSlug = null, onClose, onCreated }: CreateVerbandDialogProps) {
    const { t } = useTranslation();
    const [name, setName] = useState('');
    const [slug, setSlug] = useState('');
    const [slugEdited, setSlugEdited] = useState(false);
    const [parent, setParent] = useState<string>(parentSlug ?? '');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const effectiveSlug = slugEdited ? slug : slugFromName(name);
    const slugValid = isValidSlug(effectiveSlug);
    const canSubmit = name.trim() !== '' && slugValid;

    const handleSubmit = async () => {
        setBusy(true);
        setError(null);
        try {
            const created = await createVerband(name.trim(), effectiveSlug, parent || null);
            onCreated(created.slug);
        } catch (e) {
            console.error('Failed to create association:', e);
            const reason = verbandError(e);
            setError(
                reason === 'slugTaken' ? t('verbaende.errors.slugTaken') : reason === 'invalid' ? t('verbaende.errors.invalid') : t('verbaende.errors.failed')
            );
            setBusy(false);
        }
    };

    return (
        <Dialog
            title={t('verbaende.create.title')}
            text={t('verbaende.create.text')}
            busy={busy}
            error={error}
            submitLabel={busy ? t('verbaende.create.saving') : t('verbaende.create.submit')}
            canSubmit={canSubmit}
            onSubmit={handleSubmit}
            onClose={onClose}
        >
            <Field label={t('verbaende.fields.name')}>
                <input
                    className="input"
                    value={name}
                    autoFocus
                    disabled={busy}
                    placeholder={t('verbaende.fields.namePlaceholder')}
                    onChange={(e) => setName(e.target.value)}
                />
            </Field>
            <Field
                label={t('verbaende.fields.slug')}
                hint={effectiveSlug !== '' && !slugValid ? t('verbaende.fields.slugInvalid') : t('verbaende.fields.slugHint')}
            >
                <input
                    className="input"
                    value={effectiveSlug}
                    disabled={busy}
                    onChange={(e) => {
                        setSlugEdited(true);
                        setSlug(e.target.value.trim());
                    }}
                />
            </Field>
            {SUB_ASSOCIATIONS_ENABLED && (
                <Field label={t('verbaende.fields.parent')}>
                    <select className="input" value={parent} disabled={busy} onChange={(e) => setParent(e.target.value)}>
                        <option value="">{t('verbaende.fields.noParent')}</option>
                        {verbaende.map((v) => (
                            <option key={v.slug} value={v.slug}>
                                {v.name}
                            </option>
                        ))}
                    </select>
                </Field>
            )}
        </Dialog>
    );
}
