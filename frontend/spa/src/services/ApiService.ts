import { createApiService, ApiService } from '@hopps/api-client';

import authService from '@/services/auth/auth.service.ts';
import { organizationSelection } from '@/services/organizationSelection';

const orgBaseUrl = import.meta.env.VITE_API_ORG_URL;

const apiService: ApiService = createApiService({
    orgBaseUrl: orgBaseUrl,
    getAccessToken: () => authService.getAuthToken(),
    refreshToken: () => authService.refreshToken(),
    // Read per request, so a switch takes effect without rebuilding the client.
    getOrganizationSlug: () => organizationSelection.get(),
});
export default apiService;
