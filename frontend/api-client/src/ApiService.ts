import { Client } from './services/OrgService';
import { AuthenticatedHttpClient } from './AuthenticatedHttpClient';

export interface ApiServiceOptions {
    orgBaseUrl: string;
    getAccessToken?: () => string | undefined;
    refreshToken?: () => Promise<boolean>;
    /** Slug of the selected organization; requests then go to `{orgBaseUrl}/v/{slug}/…`. */
    getOrganizationSlug?: () => string | undefined;
}

export class ApiService {
    private authenticatedHttpClient: AuthenticatedHttpClient;
    public orgService: Client;

    constructor(options: ApiServiceOptions) {
        const { orgBaseUrl, getAccessToken, refreshToken, getOrganizationSlug } = options;

        if (!orgBaseUrl || orgBaseUrl === '') {
            throw new Error('orgBaseUrl for hopps api service is missing.');
        }

        this.authenticatedHttpClient = new AuthenticatedHttpClient({
            getAccessToken,
            refreshToken,
            getOrganizationSlug,
            baseUrl: orgBaseUrl,
        });
        this.orgService = new Client(orgBaseUrl, this.authenticatedHttpClient);
    }
}

export const createApiService = (options: ApiServiceOptions) => {
    return new ApiService(options);
};
