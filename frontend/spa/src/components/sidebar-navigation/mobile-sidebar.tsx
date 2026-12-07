import { Dialog, DialogContent, DialogTitle, DialogTrigger } from '@radix-ui/react-dialog';
import * as React from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router-dom';

import { SetupNavItem } from './setup-nav-item';
import { menuConfig, userMenuConfig } from './shared/menu-config';
import { MenuBadge } from './shared/MenuBadge';
import { SidebarLegalLinks } from './shared/SidebarLegalLinks';
import type { MenuItem } from './shared/types';
import { useMenuBadges } from './shared/use-menu-badges';

import { OrganizationSwitcher } from '@/components/OrganizationSwitcher';
import Icon from '@/components/ui/Icon';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';
import authService from '@/services/auth/auth.service.ts';
import { useStore } from '@/store/store.ts';

const MobileSidebar: React.FC = () => {
    const location = useLocation();
    // Asks before it leaves a form with unsaved changes.
    const navigate = useGuardedNavigate();
    const { t } = useTranslation();
    const [isOpen, setIsOpen] = React.useState(false);
    // A manager of an association without organization sees only the association overviews (see AssociationOnlyGuard).
    const associationOnly = useStore((state) => state.associationHome != null);
    const badges = useMenuBadges();

    const isItemActive = (path: string) => {
        const cleanPath = path.split('?')[0];
        return location.pathname === cleanPath || location.pathname.startsWith(cleanPath + '/');
    };

    const handleNavigation = (path: string) => {
        // Keep the drawer open when the user decides to stay on the page.
        if (navigate(path)) setIsOpen(false);
    };

    const organizationItems = associationOnly ? [] : menuConfig;
    const mainItems = organizationItems.filter((item) => !item.isAdmin);
    const adminItems = organizationItems.filter((item) => item.isAdmin);
    const userItems = associationOnly ? userMenuConfig.filter((item) => item.id !== 'profile') : userMenuConfig;

    const renderNavItem = (item: MenuItem) => {
        const active = isItemActive(item.path);
        const count = badges[item.id] ?? 0;

        return (
            <div key={item.id}>
                <button
                    type="button"
                    onClick={() => handleNavigation(item.path)}
                    className={`
                        w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium
                        transition-colors duration-150
                        focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1
                        ${active ? 'bg-purple-100 dark:bg-purple-300 text-primary dark:text-purple-950' : 'text-grey-900 dark:text-grey-800 hover:bg-hover-effect dark:hover:bg-purple-200'}
                    `}
                >
                    <span className="flex-shrink-0">{typeof item.icon === 'string' ? <Icon icon={item.icon} size={18} /> : <item.icon size={18} />}</span>
                    <span className="flex-1 text-left">{t(item.label)}</span>
                    {item.badgeLabel && <MenuBadge count={count} label={t(item.badgeLabel, { count })} />}
                </button>
            </div>
        );
    };

    return (
        <Dialog open={isOpen} onOpenChange={setIsOpen}>
            <DialogTrigger asChild>
                <button
                    className="fixed top-4 left-4 z-50 flex items-center justify-center w-10 h-10 rounded-lg bg-background-secondary shadow-md border border-separator focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
                    aria-label={t('menu.openMenu')}
                >
                    <Icon icon="HamburgerMenu" size={20} />
                </button>
            </DialogTrigger>
            <DialogContent className="fixed inset-0 z-40 flex p-0 bg-transparent border-none">
                <DialogTitle className="sr-only">{t('menu.navigation')}</DialogTitle>

                <div className="relative w-[85vw] max-w-[280px] h-full bg-background-secondary shadow-xl flex flex-col animate-in slide-in-from-left duration-300">
                    <div className="flex items-center justify-between h-16 px-4 flex-shrink-0">
                        <div className="flex items-center gap-3">
                            <img src="/logo.svg" alt="hopps logo" className="w-8 h-8" />
                            <span className="text-primary font-bold text-xl tracking-tight">hopps</span>
                        </div>
                        <button
                            onClick={() => setIsOpen(false)}
                            className="flex items-center justify-center w-8 h-8 rounded-lg hover:bg-hover-effect dark:hover:bg-purple-200 transition-colors"
                            aria-label={t('common.close')}
                        >
                            <Icon icon="Cross1" size={16} />
                        </button>
                    </div>

                    <div className="flex-shrink-0 px-2">
                        <OrganizationSwitcher collapsed={false} onNavigated={() => setIsOpen(false)} />
                        {!associationOnly && <SetupNavItem collapsed={false} onNavigated={() => setIsOpen(false)} />}
                        <div className="mx-1 mt-2 border-t border-separator" />
                    </div>

                    <nav className="flex-1 overflow-y-auto px-2 py-2 space-y-1">{mainItems.map(renderNavItem)}</nav>

                    <div className="flex-shrink-0 px-2 pb-4 space-y-1">
                        {adminItems.map(renderNavItem)}
                        {userItems.map(renderNavItem)}
                        <button
                            type="button"
                            onClick={() => authService.logout().catch((e) => console.error('Failed to logout:', e))}
                            className="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium text-[var(--negative)] transition-colors duration-150 hover:bg-hover-effect dark:hover:bg-purple-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1"
                        >
                            <Icon icon="Exit" size={18} />
                            <span className="flex-1 text-left">{t('header.logout')}</span>
                        </button>
                        <SidebarLegalLinks onNavigated={() => setIsOpen(false)} />
                    </div>
                </div>

                <div className="flex-1 bg-black/40 animate-in fade-in duration-300" onClick={() => setIsOpen(false)} />
            </DialogContent>
        </Dialog>
    );
};

export default MobileSidebar;
