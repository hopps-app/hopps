import { CaretSortIcon } from '@radix-ui/react-icons';
import * as Tooltip from '@radix-ui/react-tooltip';
import { Building2, ChevronRight } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router-dom';

import {
    BaseDropdownMenu,
    DropdownMenuCheckboxItem,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuLabel,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/shadecn/BaseDropdownMenu';
import { useMyOrganizations } from '@/hooks/queries/useProfile';
import { useMyVerbaende } from '@/hooks/queries/useVerband';
import { useOrganizationLogoUrl } from '@/hooks/use-organization-logo';
import { useSwitchOrganization } from '@/hooks/use-switch-organization';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';
import { useStore } from '@/store/store';

/** The page with the organization's details, logo and members. */
const DETAILS_PATH = '/admin/ngo-details';

/** First letter of the organization's name, the switcher's icon without a logo. */
function initialOf(name: string | undefined): string {
    return name?.trim().charAt(0).toUpperCase() ?? '';
}

/** The slug of the association overview on screen, if any. */
function verbandSlugOf(pathname: string): string | undefined {
    return /^\/verband\/([^/]+)/.exec(pathname)?.[1];
}

/**
 * The organization the user works in, at the top of the menu: its logo and name. With only that one organization it leads to
 * the organization details. With more than one organization or at least one association it opens a menu that leads to the
 * details, switches between the organizations and leads to the overviews of the associations they manage.
 *
 * The organizations are the user's memberships and those reached as a manager of their association, which are marked.
 * A platform administrator who opened an organization through support access gets that one in addition, marked too;
 * the organizations they could open are not listed.
 * A switch goes through {@link useSwitchOrganization}: it reloads into the organization, so nothing of the previous
 * one can leak into it. An association overview is a page of its own and opens without a switch.
 */
export function OrganizationSwitcher({
    collapsed,
    onNavigated,
}: {
    collapsed: boolean;
    /** Called after it led to the details or an association overview, e.g. to close the mobile drawer. A switch reloads instead. */
    onNavigated?: () => void;
}) {
    const { t } = useTranslation();
    const { pathname } = useLocation();
    const navigate = useGuardedNavigate();
    const switchTo = useSwitchOrganization();
    const storeOrganization = useStore((s) => s.organization);
    const { data: organizations } = useMyOrganizations();
    const { data: verbaende = [] } = useMyVerbaende();
    const logoUrl = useOrganizationLogoUrl();

    if (!organizations) {
        return null;
    }

    const currentOrganization = organizations.find((o) => o.current);
    // A manager of an association without organization has none, and so no details to lead to.
    const inOrganization = currentOrganization != null || storeOrganization != null;
    const canSwitch = organizations.length > 1 || verbaende.length > 0;
    if (!inOrganization && !canSwitch) {
        return null;
    }

    const verbandName = (slug: string | undefined) => verbaende.find((v) => v.slug === slug)?.name;
    // Without an organization (a manager who belongs to none) the trigger names the association on screen.
    const onScreenVerband = verbandSlugOf(pathname);
    const currentName = currentOrganization?.name ?? storeOrganization?.name ?? verbandName(onScreenVerband) ?? verbaende[0]?.name ?? '';
    const label = t('organizationSwitcher.label');
    const detailsLabel = t('organization.details.title');
    const onDetails = pathname === DETAILS_PATH || pathname.startsWith(`${DETAILS_PATH}/`);

    const goToDetails = () => {
        if (navigate(DETAILS_PATH)) onNavigated?.();
    };

    const avatar =
        inOrganization && logoUrl ? (
            <span className="flex h-7 w-7 flex-shrink-0 items-center justify-center overflow-hidden rounded-lg border border-separator bg-white">
                <img src={logoUrl} alt="" className="h-full w-full object-contain p-0.5" />
            </span>
        ) : (
            <span className="flex h-7 w-7 flex-shrink-0 items-center justify-center rounded-lg bg-purple-100 text-sm font-bold text-primary dark:bg-purple-300 dark:text-purple-950">
                {initialOf(currentName)}
            </span>
        );

    const rowClass = `
        group w-full flex items-center gap-2.5 rounded-[10px] text-sm font-semibold transition-colors duration-150
        focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1
        ${collapsed ? 'justify-center p-2' : 'px-2 py-2'}
        ${onDetails ? 'bg-purple-100 dark:bg-purple-300 text-primary dark:text-purple-950' : 'text-grey-900 dark:text-grey-800 hover:bg-hover-effect dark:hover:bg-purple-200'}
    `;

    const withTooltip = (node: ReactNode, content: ReactNode) => (
        <Tooltip.Provider delayDuration={0}>
            <Tooltip.Root>
                <Tooltip.Trigger asChild>{node}</Tooltip.Trigger>
                <Tooltip.Portal>
                    <Tooltip.Content
                        side="right"
                        sideOffset={8}
                        className="z-50 rounded-md bg-grey-black px-2.5 py-1.5 text-xs font-medium text-white shadow-lg animate-in fade-in-0 zoom-in-95"
                    >
                        {content}
                        <Tooltip.Arrow className="fill-grey-black" />
                    </Tooltip.Content>
                </Tooltip.Portal>
            </Tooltip.Root>
        </Tooltip.Provider>
    );

    if (!canSwitch) {
        const link = (
            <button
                type="button"
                onClick={goToDetails}
                aria-label={`${detailsLabel}: ${currentName}`}
                aria-current={onDetails ? 'page' : undefined}
                className={rowClass}
            >
                {avatar}
                {!collapsed && (
                    <>
                        <span className="min-w-0 flex-1 truncate text-left">{currentName}</span>
                        <ChevronRight
                            className="h-4 w-4 flex-shrink-0 text-grey-700 opacity-0 transition-opacity group-hover:opacity-100 group-focus-visible:opacity-100"
                            aria-hidden="true"
                        />
                    </>
                )}
            </button>
        );
        return collapsed ? withTooltip(link, currentName) : link;
    }

    const trigger = (
        <DropdownMenuTrigger asChild>
            <button type="button" aria-label={currentName ? `${label}: ${currentName}` : label} className={rowClass}>
                {avatar}
                {!collapsed && (
                    <>
                        <span className="min-w-0 flex-1 truncate text-left">{currentName}</span>
                        <CaretSortIcon className="h-4 w-4 flex-shrink-0 text-grey-700" aria-hidden="true" />
                    </>
                )}
            </button>
        </DropdownMenuTrigger>
    );

    return (
        <BaseDropdownMenu>
            {collapsed
                ? withTooltip(
                      trigger,
                      <>
                          {label}
                          {currentName && <span className="opacity-70"> · {currentName}</span>}
                      </>
                  )
                : trigger}
            <DropdownMenuContent className="w-64" align="start" side={collapsed ? 'right' : 'bottom'}>
                {inOrganization && (
                    <>
                        <DropdownMenuItem onSelect={goToDetails} aria-current={onDetails ? 'page' : undefined}>
                            <Building2 aria-hidden="true" />
                            {detailsLabel}
                        </DropdownMenuItem>
                        <DropdownMenuSeparator />
                    </>
                )}
                {verbaende.length > 0 && (
                    <>
                        <DropdownMenuLabel>{t('organizationSwitcher.associations')}</DropdownMenuLabel>
                        {verbaende.map((verband) => (
                            <DropdownMenuItem
                                key={verband.slug}
                                aria-current={verband.slug === onScreenVerband ? 'page' : undefined}
                                onSelect={() => {
                                    if (verband.slug && navigate(`/verband/${verband.slug}`)) onNavigated?.();
                                }}
                            >
                                <span className="flex min-w-0 flex-col">
                                    <span className="truncate">{verband.name}</span>
                                    <span className="text-xs text-grey-700">{t('organizationSwitcher.associationOverview')}</span>
                                </span>
                            </DropdownMenuItem>
                        ))}
                    </>
                )}
                {verbaende.length > 0 && organizations.length > 0 && <DropdownMenuSeparator />}
                {organizations.length > 0 && (
                    <>
                        <DropdownMenuLabel>{label}</DropdownMenuLabel>
                        <DropdownMenuSeparator />
                    </>
                )}
                {organizations.map((organization) => (
                    <DropdownMenuCheckboxItem
                        key={organization.slug}
                        checked={!!organization.current}
                        className="cursor-pointer"
                        onSelect={() => {
                            if (!organization.current && organization.slug) void switchTo(organization.slug);
                        }}
                    >
                        <span className="flex min-w-0 flex-col">
                            <span className="truncate">{organization.name}</span>
                            {organization.viaVerband && (
                                <span className="text-xs text-grey-700">
                                    {t('organizationSwitcher.viaAssociation', { name: verbandName(organization.viaVerband) ?? organization.viaVerband })}
                                </span>
                            )}
                            {organization.supportAccess && <span className="text-xs text-grey-700">{t('organizationSwitcher.supportAccess')}</span>}
                        </span>
                        {organization.current && <span className="sr-only"> ({t('organizationSwitcher.current')})</span>}
                    </DropdownMenuCheckboxItem>
                ))}
            </DropdownMenuContent>
        </BaseDropdownMenu>
    );
}

export default OrganizationSwitcher;
