import { ApiException } from '@hopps/api-client';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { openOrganization, openVerband } from './supportAccess';

/**
 * Which text explains a failed opening, below the prefix of the organization's or association's texts. The backend
 * refuses with 409 and a code if the administrator cannot become a person in hopps: the account has no e-mail address,
 * or the address belongs to somebody else.
 */
function failureKey(error: unknown): string {
    if (ApiException.isApiException(error) && error.status === 409) {
        let code: unknown;
        try {
            code = (JSON.parse(error.response) as { code?: unknown }).code;
        } catch {
            // Not JSON: the general text below.
        }
        if (code === 'SUPPORT_ACCOUNT_WITHOUT_EMAIL') return 'emailMissing';
        if (code === 'SUPPORT_ACCOUNT_EMAIL_IN_USE') return 'emailInUse';
    }
    return 'failed';
}

/**
 * "Verein öffnen" for a list or a detail page: which organization is being opened right now (to disable its button),
 * and what to tell the administrator if it did not work.
 */
export function useOpenOrganization() {
    return useOpenInMemberApp<number>(openOrganization, 'organizations.open');
}

/**
 * "Verband öffnen" for a list or a detail page: which association (by slug) is being opened right now, and what to tell
 * the administrator if it did not work.
 */
export function useOpenVerband() {
    return useOpenInMemberApp<string>(openVerband, 'verbaende.open');
}

function useOpenInMemberApp<K>(openTarget: (key: K) => Promise<void>, textPrefix: string) {
    const { t } = useTranslation();
    const [openingId, setOpeningId] = useState<K | null>(null);
    const [error, setError] = useState<string | null>(null);

    const open = useCallback(
        async (key: K) => {
            setOpeningId(key);
            setError(null);
            try {
                await openTarget(key);
            } catch (e) {
                console.error('Failed to open in the member app:', e);
                setError(t(`${textPrefix}.${failureKey(e)}`));
            } finally {
                setOpeningId(null);
            }
        },
        [t, openTarget, textPrefix]
    );

    return { open, openingId, error };
}
