import { ArrowUpRight, LifeBuoy } from 'lucide-react';
import { useTranslation } from 'react-i18next';

import { useMyProfile } from '@/hooks/queries/useProfile';
import { adminPortalUrl } from '@/lib/adminPortal';
import { useStore } from '@/store/store';

/**
 * The notice of support access: title, what it means here, and the way back to the admin portal if its address is
 * configured. Shared by the organization banner and the association overview.
 */
export function SupportAccessNotice({ description }: { description: string }) {
    const { t } = useTranslation();
    const portal = adminPortalUrl();

    return (
        <div
            role="status"
            data-testid="support-access-banner"
            className="mb-4 flex flex-col gap-3 rounded-[14px] border border-[var(--warning-border)] bg-[var(--warning-surface)] px-4 py-3 sm:mb-5 sm:flex-row sm:items-center"
        >
            <LifeBuoy className="hidden h-5 w-5 shrink-0 text-[var(--warning)] sm:block" aria-hidden="true" />
            <div className="min-w-0 flex-1 text-sm text-foreground">
                <p className="font-bold">{t('supportAccess.title')}</p>
                <p className="mt-0.5">{description}</p>
            </div>
            {portal && (
                <a
                    href={portal}
                    className="inline-flex shrink-0 items-center gap-1 self-start rounded-lg text-sm font-bold text-foreground underline underline-offset-2 hover:no-underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary sm:self-center"
                >
                    {t('supportAccess.backToPortal')}
                    <ArrowUpRight className="h-4 w-4" aria-hidden="true" />
                </a>
            )}
        </div>
    );
}

/**
 * Tells a platform administrator that they work in this organization through support access: under their own login,
 * with all of the owner's rights, without being a member. Shown on every page for as long as that holds, with the way
 * back to the admin portal if its address is configured. Nothing for anyone else.
 */
export function SupportAccessBanner() {
    const { t } = useTranslation();
    // A manager of an association without organization has no profile to ask for (see AssociationOnlyGuard).
    const associationOnly = useStore((state) => state.associationHome != null);
    const { data: profile } = useMyProfile({ enabled: !associationOnly });

    if (!profile?.supportAccess) {
        return null;
    }

    return <SupportAccessNotice description={t('supportAccess.description', { organization: profile.organizationName ?? '' })} />;
}

export default SupportAccessBanner;
