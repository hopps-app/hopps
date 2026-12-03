import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { appointManager, verbandError } from './api';
import Dialog, { Field } from './Dialog';

type AppointManagerDialogProps = {
    verband: { slug: string; name: string };
    onClose: () => void;
    onAppointed: () => void;
};

/** Simple shape check only; the backend decides. */
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/**
 * Appoints a manager of an association by name and email. A new address gets an invitation to set a password, a
 * person with an account gets a notice; the answer does not tell the two apart.
 */
export default function AppointManagerDialog({ verband, onClose, onAppointed }: AppointManagerDialogProps) {
    const { t } = useTranslation();
    const [firstName, setFirstName] = useState('');
    const [lastName, setLastName] = useState('');
    const [email, setEmail] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const canSubmit = firstName.trim() !== '' && lastName.trim() !== '' && EMAIL.test(email.trim());

    const handleSubmit = async () => {
        setBusy(true);
        setError(null);
        try {
            await appointManager(verband.slug, firstName.trim(), lastName.trim(), email.trim());
            onAppointed();
        } catch (e) {
            console.error('Failed to appoint manager:', e);
            const reason = verbandError(e);
            setError(
                reason === 'alreadyManager'
                    ? t('verbaende.errors.alreadyManager')
                    : reason === 'invalid'
                      ? t('verbaende.errors.invalid')
                      : t('verbaende.errors.failed')
            );
            setBusy(false);
        }
    };

    return (
        <Dialog
            title={t('verbaende.managers.appointTitle')}
            text={t('verbaende.managers.appointText', { name: verband.name })}
            busy={busy}
            error={error}
            submitLabel={busy ? t('verbaende.managers.appointing') : t('verbaende.managers.appoint')}
            canSubmit={canSubmit}
            onSubmit={handleSubmit}
            onClose={onClose}
        >
            <div className="grid grid-cols-2 gap-3">
                <Field label={t('verbaende.fields.firstName')}>
                    <input className="input" value={firstName} autoFocus disabled={busy} onChange={(e) => setFirstName(e.target.value)} />
                </Field>
                <Field label={t('verbaende.fields.lastName')}>
                    <input className="input" value={lastName} disabled={busy} onChange={(e) => setLastName(e.target.value)} />
                </Field>
            </div>
            <Field label={t('verbaende.fields.email')}>
                <input className="input" type="email" value={email} disabled={busy} onChange={(e) => setEmail(e.target.value)} />
            </Field>
        </Dialog>
    );
}
