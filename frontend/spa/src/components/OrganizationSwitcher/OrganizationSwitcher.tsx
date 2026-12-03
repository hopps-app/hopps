import { CaretSortIcon } from '@radix-ui/react-icons';
import * as Tooltip from '@radix-ui/react-tooltip';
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
import { useSwitchOrganization } from '@/hooks/use-switch-organization';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';
import { useStore } from '@/store/store';

/** First letter of the organization's name, the switcher's icon. */
function initialOf(name: string | undefined): string {
    return name?.trim().charAt(0).toUpperCase() ?? '';
}

/** The slug of the association overview on screen, if any. */
function verbandSlugOf(pathname: string): string | undefined {
    return /^\/verband\/([^/]+)/.exec(pathname)?.[1];
}

/**
 * Switches between the organizations the user works in and leads to the overviews of the associations they manage.
 * Shown with more than one organization or at least one association.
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
    /** Called after it led to an association overview, e.g. to close the mobile drawer. A switch reloads instead. */
    onNavigated?: () => void;
}) {
    const { t } = useTranslation();
    const { pathname } = useLocation();
    const navigate = useGuardedNavigate();
    const switchTo = useSwitchOrganization();
    const storeOrganizationName = useStore((s) => s.organization?.name);
    const { data: organizations } = useMyOrganizations();
    const { data: verbaende = [] } = useMyVerbaende();

    if (!organizations || (organizations.length <= 1 && verbaende.length === 0)) {
        return null;
    }

    const verbandName = (slug: string | undefined) => verbaende.find((v) => v.slug === slug)?.name;
    // Without an organization (a manager who belongs to none) the trigger names the association on screen.
    const onScreenVerband = verbandSlugOf(pathname);
    const currentName = organizations.find((o) => o.current)?.name ?? storeOrganizationName ?? verbandName(onScreenVerband) ?? verbaende[0]?.name ?? '';
    const label = t('organizationSwitcher.label');

    const badge = (
        <span className="flex-shrink-0 w-6 h-6 rounded-md bg-purple-100 dark:bg-purple-300 text-primary dark:text-purple-950 flex items-center justify-center text-xs font-bold">
            {initialOf(currentName)}
        </span>
    );

    const trigger = (
        <DropdownMenuTrigger asChild>
            <button
                type="button"
                aria-label={currentName ? `${label}: ${currentName}` : label}
                className={`w-full flex items-center gap-2.5 rounded-lg text-sm font-medium text-grey-900 dark:text-grey-800 transition-colors duration-150 hover:bg-hover-effect dark:hover:bg-purple-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1 ${collapsed ? 'justify-center p-2' : 'px-3 py-2'}`}
            >
                {badge}
                {!collapsed && (
                    <>
                        <span className="flex-1 text-left truncate">{currentName}</span>
                        <CaretSortIcon className="w-4 h-4 flex-shrink-0 text-grey-700" aria-hidden="true" />
                    </>
                )}
            </button>
        </DropdownMenuTrigger>
    );

    return (
        <BaseDropdownMenu>
            {collapsed ? (
                <Tooltip.Provider delayDuration={0}>
                    <Tooltip.Root>
                        <Tooltip.Trigger asChild>{trigger}</Tooltip.Trigger>
                        <Tooltip.Portal>
                            <Tooltip.Content
                                side="right"
                                sideOffset={8}
                                className="z-50 rounded-md bg-grey-black px-2.5 py-1.5 text-xs font-medium text-white shadow-lg animate-in fade-in-0 zoom-in-95"
                            >
                                {label}
                                {currentName && <span className="opacity-70"> · {currentName}</span>}
                                <Tooltip.Arrow className="fill-grey-black" />
                            </Tooltip.Content>
                        </Tooltip.Portal>
                    </Tooltip.Root>
                </Tooltip.Provider>
            ) : (
                trigger
            )}
            <DropdownMenuContent className="w-64" align="start" side={collapsed ? 'right' : 'bottom'}>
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
