import { CurrentOrganizationInput } from '@hopps/api-client';
import { CaretSortIcon } from '@radix-ui/react-icons';
import * as Tooltip from '@radix-ui/react-tooltip';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';

import {
    BaseDropdownMenu,
    DropdownMenuCheckboxItem,
    DropdownMenuContent,
    DropdownMenuLabel,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/shadecn/BaseDropdownMenu';
import { allowLeavingPage, hasUnsavedChanges } from '@/hooks/use-unsaved-changes-warning';
import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';
import { useStore } from '@/store/store';

const myOrganizationsKey = ['my-organizations'] as const;

/** First letter of the organization's name, the switcher's icon. */
function initialOf(name: string | undefined): string {
    return name?.trim().charAt(0).toUpperCase() ?? '';
}

/**
 * Switches between the organizations the user is a member of. Only shown with more than one membership.
 *
 * A switch stores the slug (in the path prefix /v/{slug} of every request from then on), saves it as the last selected organization on
 * the server and reloads to the dashboard: the full reload drops every React Query and Zustand cache of the previous
 * organization, so nothing of it can leak into the next one.
 */
export function OrganizationSwitcher({ collapsed }: { collapsed: boolean }) {
    const { t } = useTranslation();
    const storeOrganizationName = useStore((s) => s.organization?.name);
    const { data: organizations } = useQuery({
        queryKey: myOrganizationsKey,
        queryFn: () => apiService.orgService.getMyOrganizations(),
    });

    if (!organizations || organizations.length <= 1) {
        return null;
    }

    const currentName = organizations.find((o) => o.current)?.name ?? storeOrganizationName ?? '';
    const label = t('organizationSwitcher.label');

    const switchTo = async (slug: string) => {
        // Ask before anything changes: once the slug is stored, every request of this tab, saving the open form
        // included, acts in the new organization. The browser's own beforeunload prompt would come too late.
        if (hasUnsavedChanges()) {
            if (!window.confirm(t('common.unsavedChangesWarning'))) return;
            allowLeavingPage();
        }
        try {
            await apiService.orgService.setMyCurrentOrganization(CurrentOrganizationInput.fromJS({ slug }));
        } catch (e) {
            // Only the default for later logins is lost; this browser still switches through the stored slug.
            console.error('Failed to save the selected organization:', e);
        }
        organizationSelection.set(slug);
        window.location.assign('/dashboard');
    };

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
            <DropdownMenuContent className="w-56" align="start" side={collapsed ? 'right' : 'bottom'}>
                <DropdownMenuLabel>{label}</DropdownMenuLabel>
                <DropdownMenuSeparator />
                {organizations.map((organization) => (
                    <DropdownMenuCheckboxItem
                        key={organization.slug}
                        checked={!!organization.current}
                        className="cursor-pointer"
                        onSelect={() => {
                            if (!organization.current && organization.slug) void switchTo(organization.slug);
                        }}
                    >
                        <span className="truncate">{organization.name}</span>
                        {organization.current && <span className="sr-only"> ({t('organizationSwitcher.current')})</span>}
                    </DropdownMenuCheckboxItem>
                ))}
            </DropdownMenuContent>
        </BaseDropdownMenu>
    );
}

export default OrganizationSwitcher;
