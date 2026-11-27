export const ORGANIZATION_HEADER = 'X-Hopps-Organization';

export class IConfig {
  /**
   * Returns a valid value for the Authorization header.
   * Used to dynamically inject the current auth header.
   */
  getAccessToken?: () => string | undefined;
  /**
   * Attempts to refresh the access token.
   * Returns true if the token was successfully refreshed, false otherwise.
   */
  refreshToken?: () => Promise<boolean>;
  /**
   * Returns the slug of the currently selected organization.
   * When set, it is sent as the X-Hopps-Organization header.
   */
  getOrganizationSlug?: () => string | undefined;
}


export class AuthenticatedHttpClient {
  private readonly config;

  constructor(config: IConfig) {
    this.config = config;
  }

  async fetch(url: string, init: RequestInit): Promise<Response> {
    // Attach the current token
    // getAccessToken is optional on IConfig, so guard the call rather than invoking it unconditionally.
    const token = this.config.getAccessToken?.();
    const organizationSlug = this.config.getOrganizationSlug?.();
    init.headers = {
      ...init.headers,
      ...(token && { Authorization: `Bearer ${token}` }),
      ...(organizationSlug && { [ORGANIZATION_HEADER]: organizationSlug }),
    };

    let response = await fetch(url, init);

    if (response.status === 401 && this.config.refreshToken) {
      const refreshed = await this.config.refreshToken();
      if (refreshed) {
        // Retry the request with the new token
        const newToken = this.config.getAccessToken?.();
        const retrySlug = this.config.getOrganizationSlug?.();
        init.headers = {
          ...init.headers,
          ...(newToken && { Authorization: `Bearer ${newToken}` }),
          ...(retrySlug && { [ORGANIZATION_HEADER]: retrySlug }),
        };
        response = await fetch(url, init);
      }
    }

    return response;
  }
}
