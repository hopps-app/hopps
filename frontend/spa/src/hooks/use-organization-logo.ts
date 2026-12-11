import { useEffect, useState } from 'react';

import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

/**
 * Address of the current organization's logo for an `img`, or null while it loads, when it has none or the stored image
 * is gone. Loaded again whenever the organization in the store is replaced, e.g. after its details were saved.
 */
export function useOrganizationLogoUrl(): string | null {
    const organization = useStore((state) => state.organization);
    const [url, setUrl] = useState<string | null>(null);

    useEffect(() => {
        if (!organization?.hasLogo) {
            setUrl(null);
            return;
        }
        let cancelled = false;
        apiService.orgService
            .logoGET()
            .then((response) => {
                if (!cancelled) setUrl(URL.createObjectURL(response.data));
            })
            .catch(() => {
                if (!cancelled) setUrl(null);
            });
        return () => {
            cancelled = true;
        };
    }, [organization]);

    // Frees each address once a newer one replaces it or the component goes away.
    useEffect(
        () => () => {
            if (url) URL.revokeObjectURL(url);
        },
        [url]
    );

    return url;
}
