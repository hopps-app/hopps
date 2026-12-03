import { DoubleArrowLeftIcon, DoubleArrowRightIcon, PersonIcon } from '@radix-ui/react-icons';
import * as Tooltip from '@radix-ui/react-tooltip';
import * as React from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router-dom';

import { SetupNavItem } from './setup-nav-item';
import { menuConfig, userMenuConfig } from './shared/menu-config';
import { MenuBadge } from './shared/MenuBadge';
import type { MenuItem } from './shared/types';
import { useMenuBadges } from './shared/use-menu-badges';

import { OrganizationSwitcher } from '@/components/OrganizationSwitcher';
import DropdownMenu, { DropdownMenuItem } from '@/components/ui/DropdownMenu.tsx';
import Icon from '@/components/ui/Icon';
import { MoreVerticalIcon } from '@/components/ui/icons/lineIcons';
import { useMyProfile } from '@/hooks/queries/useProfile';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';
import authService from '@/services/auth/auth.service.ts';
import { useStore } from '@/store/store.ts';

type DesktopSidebarProps = {
    collapsed: boolean;
    onToggle: () => void;
};

const DesktopSidebar: React.FC<DesktopSidebarProps> = ({ collapsed, onToggle }) => {
    const location = useLocation();
    // Asks before it leaves a form with unsaved changes. Logging out does not need it: that leaves the
    // document altogether, which the beforeunload handler already covers.
    const navigate = useGuardedNavigate();
    const { t } = useTranslation();
    const { user, isAuthenticated } = useStore();
    // A manager of an association without organization sees only the association overviews (see AssociationOnlyGuard):
    // no organization pages, and no request that needs an organization.
    const associationOnly = useStore((state) => state.associationHome != null);
    const badges = useMenuBadges();
    // The name members gave themselves in hopps; the token's name only until the profile has loaded.
    const { data: profile } = useMyProfile({ enabled: !associationOnly });
    const displayName = profile ? [profile.firstName, profile.lastName].filter(Boolean).join(' ') : (user?.name ?? '');
    const initials = profile ? `${profile.firstName?.charAt(0) ?? ''}${profile.lastName?.charAt(0) ?? ''}`.toUpperCase() : user?.name?.charAt(0).toUpperCase();

    const userMenuItems = React.useMemo<DropdownMenuItem[]>(
        () => [
            ...userMenuConfig
                .filter((item) => !associationOnly || item.id !== 'profile')
                .map((item) => ({
                    title: t(item.label),
                    onClick: () => navigate(item.path),
                    icon: typeof item.icon === 'string' ? <Icon icon={item.icon} /> : <item.icon size={15} />,
                })),
            {
                title: t('header.logout'),
                onClick: () => authService.logout().catch((e) => console.error('Failed to logout:', e)),
                icon: <Icon icon="Exit" />,
                variant: 'destructive',
            },
        ],
        [t, navigate, associationOnly]
    );

    const isItemActive = (path: string) => {
        const cleanPath = path.split('?')[0];
        return location.pathname === cleanPath || location.pathname.startsWith(cleanPath + '/');
    };

    const organizationItems = associationOnly ? [] : menuConfig;
    const mainItems = organizationItems.filter((item) => !item.isAdmin);
    const adminItems = organizationItems.filter((item) => item.isAdmin);

    const renderNavItem = (item: MenuItem) => {
        const active = isItemActive(item.path);
        const count = badges[item.id] ?? 0;
        const badge = item.badgeLabel ? <MenuBadge count={count} label={t(item.badgeLabel, { count })} collapsed={collapsed} /> : null;

        const button = (
            <button
                type="button"
                onClick={() => navigate(item.path)}
                className={`
                    w-full flex items-center gap-3 rounded-lg text-sm font-medium
                    transition-colors duration-150
                    focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1
                    ${collapsed ? 'justify-center p-2.5' : 'px-3 py-2'}
                    ${active ? 'bg-purple-100 dark:bg-purple-300 text-primary dark:text-purple-950' : 'text-grey-900 dark:text-grey-800 hover:bg-hover-effect dark:hover:bg-purple-200'}
                `}
            >
                <span className="relative flex-shrink-0">
                    {typeof item.icon === 'string' ? <Icon icon={item.icon} size={18} /> : <item.icon size={18} />}
                    {collapsed && badge}
                </span>
                {!collapsed && <span className="flex-1 text-left truncate">{t(item.label)}</span>}
                {!collapsed && badge}
            </button>
        );

        return (
            <div key={item.id}>
                {collapsed ? (
                    <Tooltip.Root>
                        <Tooltip.Trigger asChild>{button}</Tooltip.Trigger>
                        <Tooltip.Portal>
                            <Tooltip.Content
                                side="right"
                                sideOffset={8}
                                className="z-50 rounded-md bg-grey-black px-2.5 py-1.5 text-xs font-medium text-white shadow-lg animate-in fade-in-0 zoom-in-95"
                            >
                                {t(item.label)}
                                {count > 0 && item.badgeLabel && <span className="opacity-70"> · {t(item.badgeLabel, { count })}</span>}
                                <Tooltip.Arrow className="fill-grey-black" />
                            </Tooltip.Content>
                        </Tooltip.Portal>
                    </Tooltip.Root>
                ) : (
                    button
                )}
            </div>
        );
    };

    return (
        <Tooltip.Provider delayDuration={0}>
            <aside
                className={`
                    fixed left-0 top-0 h-screen z-10 flex flex-col
                    bg-background-secondary
                    border-r border-separator
                    transition-[width] duration-300 ease-in-out
                    ${collapsed ? 'w-16' : 'w-60'}
                `}
            >
                <div className={`flex items-center h-16 flex-shrink-0 overflow-hidden ${collapsed ? 'justify-center px-2' : 'px-4 gap-3'}`}>
                    <img src="/logo.svg" alt="hopps logo" className="w-8 h-8 flex-shrink-0" />
                    {!collapsed && (
                        <span className="text-primary font-bold text-xl tracking-tight whitespace-nowrap transition-all duration-300 opacity-100">hopps</span>
                    )}
                </div>

                {/* Organization switcher (with several organizations or an association) and setup progress right under the logo, then a
                    divider before the menu. */}
                <div className="flex-shrink-0 px-2">
                    <OrganizationSwitcher collapsed={collapsed} />
                    {!associationOnly && <SetupNavItem collapsed={collapsed} />}
                    <div className="mx-1 mt-2 border-t border-separator" />
                </div>

                <nav className="flex-1 overflow-y-auto px-2 py-2 space-y-1">{mainItems.map(renderNavItem)}</nav>

                <div className="flex-shrink-0 px-2 pb-3 space-y-1">
                    {adminItems.map(renderNavItem)}

                    <div className="border-t border-separator my-2" />

                    {/* User profile */}
                    {isAuthenticated && (
                        <DropdownMenu items={userMenuItems} className="w-52" side="top">
                            <button
                                type="button"
                                className={`w-full flex items-center gap-2.5 rounded-[10px] transition-colors hover:bg-hover-effect dark:hover:bg-purple-200 focus:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1 ${collapsed ? 'justify-center p-2' : 'px-2 py-2'}`}
                            >
                                <div
                                    className="flex-shrink-0 w-8 h-8 rounded-full flex items-center justify-center font-bold text-white text-sm"
                                    style={{ background: 'linear-gradient(135deg,#7E3FB4,#9955CC)' }}
                                >
                                    {initials || <PersonIcon className="w-4 h-4" />}
                                </div>
                                {!collapsed && (
                                    <>
                                        <div className="flex flex-col min-w-0 text-left">
                                            <span className="text-[13px] font-semibold text-[#1B1B1F] dark:text-white truncate leading-tight">
                                                {displayName || 'User'}
                                            </span>
                                            <span className="text-[11px] text-[#9A9AA3] truncate leading-tight">{profile?.email ?? user?.email ?? ''}</span>
                                        </div>
                                        <MoreVerticalIcon size={16} className="ml-auto flex-shrink-0 text-grey-700" />
                                    </>
                                )}
                            </button>
                        </DropdownMenu>
                    )}

                    {/* Collapse toggle */}
                    <button
                        type="button"
                        onClick={onToggle}
                        aria-label={collapsed ? t('menu.expand') : t('menu.collapse')}
                        className={`
                            w-full flex items-center gap-3 rounded-lg text-sm
                            text-grey-800 dark:text-grey-700
                            hover:bg-hover-effect dark:hover:bg-purple-200
                            transition-colors duration-150
                            focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1
                            ${collapsed ? 'justify-center p-2.5' : 'px-3 py-2'}
                        `}
                    >
                        {collapsed ? (
                            <DoubleArrowRightIcon className="w-4 h-4" />
                        ) : (
                            <>
                                <DoubleArrowLeftIcon className="w-4 h-4" />
                                <span>{t('menu.collapse')}</span>
                            </>
                        )}
                    </button>
                </div>
            </aside>
        </Tooltip.Provider>
    );
};

export default DesktopSidebar;
