import { ApiException } from '@hopps/api-client';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { openOrganization } from './supportAccess';

/**
 * Which text explains a failed opening. The backend refuses with 409 and a code if the administrator cannot become a
 * person in hopps: the account has no e-mail address, or the address belongs to somebody else.
 */
function failureKey(error: unknown): string {
    if (ApiException.isApiException(error) && error.status === 409) {
        let code: unknown;
        try {
            code = (JSON.parse(error.response) as { code?: unknown }).code;
        } catch {
            // Not JSON: the general text below.
        }
        if (code === 'SUPPORT_ACCOUNT_WITHOUT_EMAIL') return 'organizations.open.emailMissing';
        if (code === 'SUPPORT_ACCOUNT_EMAIL_IN_USE') return 'organizations.open.emailInUse';
    }
    return 'organizations.open.failed';
}

/**
 * "Verein öffnen" for a list or a detail page: which organization is being opened right now (to disable its button),
 * and what to tell the administrator if it did not work.
 */
export function useOpenOrganization() {
    const { t } = useTranslation();
    const [openingId, setOpeningId] = useState<number | null>(null);
    const [error, setError] = useState<string | null>(null);

    const open = useCallback(
        async (organizationId: number) => {
            setOpeningId(organizationId);
            setError(null);
            try {
                await openOrganization(organizationId);
            } catch (e) {
                console.error('Failed to open the organization:', e);
                setError(t(failureKey(e)));
            } finally {
                setOpeningId(null);
            }
        },
        [t]
    );

    return { open, openingId, error };
}
