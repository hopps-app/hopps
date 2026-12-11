import type { ApiService } from '@hopps/api-client';
import { useEffect } from 'react';
import { BrowserRouter } from 'react-router-dom';

import AppRoutes from './AppRoutes';

import { ErrorBoundary } from '@/components/common/ErrorBoundary';
import { NoAccessView } from '@/components/NoAccessView';
import { OrganizationErrorView } from '@/components/OrganizationErrorView';
import { isPlatformAdminToken } from '@/lib/adminPortal';
import { consumeOrganizationEntryLink } from '@/lib/organizationEntryLink';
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

/** 403 ORGANIZATION_NOT_ACCESSIBLE: the path prefix /v/{slug} names an organization the user is no member of. */
function isOrganizationNotAccessible(error: unknown): boolean {
    return getErrorStatus(error) === 403 && getErrorBody(error)?.code === 'ORGANIZATION_NOT_ACCESSIBLE';
}

/** 403 NO_ORGANIZATION_ACCESS: the account can log in but may act in no organization at all. */
function isNoOrganizationAccess(error: unknown): boolean {
    return getErrorStatus(error) === 403 && getErrorBody(error)?.code === 'NO_ORGANIZATION_ACCESS';
}

/** `/verband/{slug}`, the overview of an association, also with a page below it; the slug, or undefined. */
function associationOfAddress(pathname: string): string | undefined {
    const match = /^\/verband\/([^/]+)/.exec(pathname);
    if (!match) return undefined;
    try {
        return decodeURIComponent(match[1]);
    } catch {
        return undefined;
    }
}

/**
 * For a person who may act in no organization: the first association they manage, whose overview they land on instead
 * of the error screen. A platform administrator who opened an association from the admin portal (support access) lands
 * on that one: they manage every association without being appointed, so none of them is listed as theirs. Associations
 * exist only on a multi-tenant installation. Asked without an organization prefix, since the person can act in none;
 * undefined if they manage none or the question fails.
 */
async function findAssociationHome(apiService: ApiService): Promise<string | undefined> {
    if (useStore.getState().instance?.tenancy === 'single') return undefined;
    organizationSelection.clear();
    // Whether the backend lets them in is decided there: an association they cannot open shows its "not found" page.
    const opened = associationOfAddress(window.location.pathname);
    if (opened && isPlatformAdminToken(authService.getAuthToken())) return opened;
    try {
        const verbaende = await apiService.orgService.getMyVerbaende();
        return verbaende.find((verband) => verband.slug)?.slug;
    } catch (error) {
        console.error('Failed to load the associations:', error);
        return undefined;
    }
}

function App() {
    const { isInitialized, setIsInitialized, organizationError, isAuthenticated, instance } = useStore();
    // const queryClient = useQueryClient();
    const loadUserOrganisation = async () => {
        const apiService = (await import('@/services/ApiService.ts')).default;
        const user = useStore.getState().user;

        useStore.getState().setAssociationHome(null);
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
            useStore.getState().setOrganization(null);
            // A manager of an association who belongs to no organization works in the association overview; the
            // routes lead there (AssociationOnlyGuard) and the app asks nothing that needs an organization.
            const associationHome = isNoOrganizationAccess(error) ? await findAssociationHome(apiService) : undefined;
            if (associationHome) {
                useStore.getState().setAssociationHome(associationHome);
                useStore.getState().setOrganizationError(false);
                return;
            }
            // 403 NO_ORGANIZATION_ACCESS: the account can log in but is not a member of any organization (older
            // backends said 404). Any other failure lands on the same screen for now, so the two are not told apart.
            console.error('Failed to load organization:', error);
            // A setup reserved for the configured owner account: the instance facts were loaded before the login, ask
            // again now that the backend can tell whether this account is the owner.
            if (useStore.getState().instance?.setupRestricted) {
                useStore.getState().setInstance(await fetchInstanceInfo());
            }
            useStore.getState().setOrganizationError(true);
        }
    };

    useEffect(() => {
        const initApp = async () => {
            try {
                // An entry link /v/{slug} (the admin portal opens an organization this way) names the organization
                // of this tab. Taken off the address first, so the login returns to the page behind it.
                consumeOrganizationEntryLink();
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
    // installation lets them do so only as the initial setup, and only the configured owner account if there is one;
    // once its organization exists, the person has to be invited by an administrator.
    if (isInitialized && isAuthenticated && organizationError) {
        return instance?.tenancy === 'single' && !instance.setupAllowed ? <NoAccessView /> : <OrganizationErrorView />;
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
