import { CurrentOrganizationInput } from '@hopps/api-client';
import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';

import { allowLeavingPage, hasUnsavedChanges } from '@/hooks/use-unsaved-changes-warning';
import apiService from '@/services/ApiService';
import { organizationSelection } from '@/services/organizationSelection';

/**
 * Switches this tab into another organization: stores the slug (in the path prefix /v/{slug} of every request from
 * then on), saves it as the last selected organization on the server and reloads to the dashboard. The full reload
 * drops every React Query and Zustand cache of the previous organization, so nothing of it can leak into the next one.
 * Used by the organization switcher and by "open" in an association overview.
 */
export function useSwitchOrganization(): (slug: string) => Promise<void> {
    const { t } = useTranslation();
    return useCallback(
        async (slug: string) => {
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
        },
        [t]
    );
}
