import { useEffect } from 'react';
import { BrowserRouter } from 'react-router-dom';

import AppRoutes from './AppRoutes';

import { ErrorBoundary } from '@/components/common/ErrorBoundary';
import { NoAccessView } from '@/components/NoAccessView';
import { OrganizationErrorView } from '@/components/OrganizationErrorView';
import { isPublicUploadPage } from '@/lib/publicUpload';
import authService from '@/services/auth/auth.service.ts';
import connectivityService from '@/services/ConnectivityService.ts';
import emojiService from '@/services/EmojiService';
import { fetchInstanceInfo } from '@/services/instance/instanceService';
import languageService from '@/services/LanguageService.ts';
import { organizationSelection } from '@/services/organizationSelection';
import themeService from '@/services/ThemeService.ts';
import { useStore } from '@/store/store.ts';
import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

/** 403 ORGANIZATION_NOT_ACCESSIBLE: the X-Hopps-Organization sent names an organization the user is no member of. */
function isOrganizationNotAccessible(error: unknown): boolean {
    return getErrorStatus(error) === 403 && getErrorBody(error)?.code === 'ORGANIZATION_NOT_ACCESSIBLE';
}

function App() {
    const { isInitialized, setIsInitialized, organizationError, isAuthenticated, instance } = useStore();
    // const queryClient = useQueryClient();
    const loadUserOrganisation = async () => {
        const apiService = (await import('@/services/ApiService.ts')).default;
        const user = useStore.getState().user;

        if (!user) {
            useStore.getState().setOrganization(null);
            useStore.getState().setOrganizationError(false);
            return;
        }

        try {
            let organisation;
            try {
                organisation = await apiService.orgService.myGET();
            } catch (error: unknown) {
                // The stored organization is no longer accessible (membership ended, organization gone, another
                // account in this browser). Drop it once and let the backend pick: the last selected, else the oldest.
                if (!isOrganizationNotAccessible(error) || !organizationSelection.get()) throw error;
                organizationSelection.clear();
                organisation = await apiService.orgService.myGET();
            }
            // Pin the organization the backend resolved, so every later request acts in it.
            if (organisation.slug) organizationSelection.set(organisation.slug);
            useStore.getState().setOrganization(organisation);
            useStore.getState().setOrganizationError(false);
        } catch (error: unknown) {
            // 403 NO_ORGANIZATION_ACCESS: the account can log in but is not a member of any organization (older
            // backends said 404). Any other failure lands on the same screen for now, so the two are not told apart.
            console.error('Failed to load organization:', error);
            useStore.getState().setOrganization(null);
            useStore.getState().setOrganizationError(true);
        }
    };

    useEffect(() => {
        const initApp = async () => {
            try {
                themeService.init();
                languageService.init();
                await emojiService.init();

                await connectivityService.checkAll();

                const { identityProviderReachable, backendReachable } = useStore.getState();

                if (backendReachable) {
                    // Needed before login: decides whether the start page offers sign-up, the initial setup, or
                    // only the login, and what to show someone who is logged in but has no organization.
                    useStore.getState().setInstance(await fetchInstanceInfo());
                }

                // Submitters on the public upload page have no account: no session check at the provider, which would
                // bounce them through a login redirect first.
                if (identityProviderReachable && !isPublicUploadPage()) {
                    const success = await authService.init();
                    if (success && authService.isAuthenticated() && backendReachable) {
                        await loadUserOrganisation();
                    }
                }
            } catch (e) {
                console.error('App initialisation failed:', e);
            } finally {
                setIsInitialized(true);
            }
        };
        initApp();
    }, [setIsInitialized]);

    // Logged in, but no organization: on the hosted SaaS they create their own organization. A single-tenant
    // installation lets them do so only as the initial setup; once its organization exists, the person has to be
    // invited by an administrator.
    if (isInitialized && isAuthenticated && organizationError) {
        return instance?.tenancy === 'single' && !instance.setupRequired ? <NoAccessView /> : <OrganizationErrorView />;
    }

    return isInitialized ? (
        <ErrorBoundary>
            <BrowserRouter>
                <AppRoutes />
            </BrowserRouter>
        </ErrorBoundary>
    ) : null;
}

export default App;
