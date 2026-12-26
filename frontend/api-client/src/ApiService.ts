import { Client } from './services/OrgService';
import { AuthenticatedHttpClient } from './AuthenticatedHttpClient';

export interface ApiServiceOptions {
    orgBaseUrl: string;
    getAccessToken?: () => string | undefined;
    refreshToken?: () => Promise<boolean>;
    /** Slug of the selected organization; requests then go to `{orgBaseUrl}/v/{slug}/…`. */
    getOrganizationSlug?: () => string | undefined;
    /** Told whether the server answered the last request, see `IConfig.onConnectionChange`. */
    onConnectionChange?: (reachable: boolean) => void;
}

export class ApiService {
    private authenticatedHttpClient: AuthenticatedHttpClient;
    public orgService: Client;

    constructor(options: ApiServiceOptions) {
        const { orgBaseUrl, getAccessToken, refreshToken, getOrganizationSlug, onConnectionChange } = options;

        if (!orgBaseUrl || orgBaseUrl === '') {
            throw new Error('orgBaseUrl for hopps api service is missing.');
        }

        this.authenticatedHttpClient = new AuthenticatedHttpClient({
            getAccessToken,
            refreshToken,
            getOrganizationSlug,
            onConnectionChange,
            baseUrl: orgBaseUrl,
        });
        this.orgService = new Client(orgBaseUrl, this.authenticatedHttpClient);
    }
}

export const createApiService = (options: ApiServiceOptions) => {
    return new ApiService(options);
};
