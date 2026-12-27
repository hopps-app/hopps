import { Scale } from 'lucide-react';
import { Fragment } from 'react';
import { useTranslation } from 'react-i18next';

import { LegalLink } from '@/components/common/LegalFooter/LegalLink';
import { type LegalLinkTarget, useLegalLinks } from '@/components/common/LegalFooter/use-legal-links';
import DropdownMenu from '@/components/ui/DropdownMenu.tsx';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';

type SidebarLegalLinksProps = {
    collapsed?: boolean;
    /** Called after it navigated inside hopps, e.g. to close the mobile menu. */
    onNavigated?: () => void;
};

/**
 * Impressum and Datenschutz at the foot of the menu, under a divider: small links, or an icon with both in a menu while the
 * sidebar is collapsed. Nothing when the operator has configured neither.
 */
export function SidebarLegalLinks({ collapsed = false, onNavigated }: SidebarLegalLinksProps) {
    const { t } = useTranslation();
    // Asks before it leaves a form with unsaved changes, like the menu items.
    const navigate = useGuardedNavigate();
    const links = useLegalLinks();

    if (links.length === 0) return null;

    const navigateTo = (route: string) => {
        if (navigate(route)) onNavigated?.();
    };

    const open = (link: LegalLinkTarget) => {
        if (link.url) {
            window.open(link.url, '_blank', 'noopener,noreferrer');
        } else {
            navigateTo(link.route);
        }
    };

    const divider = <div className="my-2 border-t border-separator" />;

    if (collapsed) {
        return (
            <>
                {divider}
                <DropdownMenu items={links.map((link) => ({ title: link.label, onClick: () => open(link) }))} label={t('legal.title')} side="right">
                    <button
                        type="button"
                        aria-label={t('legal.title')}
                        data-testid="sidebar-legal-menu"
                        className="flex w-full items-center justify-center rounded-lg p-2 text-grey-700 transition-colors duration-150 hover:bg-hover-effect hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1 dark:hover:bg-purple-200"
                    >
                        <Scale className="h-4 w-4" aria-hidden="true" />
                    </button>
                </DropdownMenu>
            </>
        );
    }

    return (
        <>
            {divider}
            <nav aria-label={t('legal.title')} className="flex flex-wrap items-center justify-center gap-x-2 gap-y-0.5 px-2 text-xs text-muted-foreground">
                {links.map((link, index) => (
                    <Fragment key={link.page}>
                        {index > 0 && <span aria-hidden="true">·</span>}
                        <LegalLink link={link} onNavigate={navigateTo} />
                    </Fragment>
                ))}
            </nav>
        </>
    );
}

export default SidebarLegalLinks;
