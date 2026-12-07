import { useTranslation } from 'react-i18next';

import { useLegalConfig } from '@/hooks/use-legal-config';
import type { LegalPageKey } from '@/services/legal/legalService';

export type LegalLinkTarget = {
    page: LegalPageKey;
    label: string;
    /** The page inside hopps that shows the content. */
    route: string;
    /** External address, when the operator links to a page elsewhere instead of providing the content. */
    url?: string;
};

const ROUTES: Record<LegalPageKey, string> = { imprint: '/impressum', privacy: '/datenschutz' };

/** The legal pages the operator has configured, Impressum first. Empty until the config has loaded. */
export function useLegalLinks(): LegalLinkTarget[] {
    const { t } = useTranslation();
    const { config, loaded } = useLegalConfig();

    if (!loaded) return [];

    return (['imprint', 'privacy'] as const)
        .filter((page) => config[page].mode !== 'none')
        .map((page) => ({
            page,
            label: t(`legal.${page}`),
            route: ROUTES[page],
            url: config[page].mode === 'url' && config[page].url ? config[page].url : undefined,
        }));
}
