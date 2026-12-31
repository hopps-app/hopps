/** Path prefix that names the organization a request acts in: `{baseUrl}/v/{slug}/…`. */
export const ORGANIZATION_PATH_PREFIX = '/v/';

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
   * When set, requests to `baseUrl` go to `{baseUrl}/v/{slug}/…` instead.
   */
  getOrganizationSlug?: () => string | undefined;
  /**
   * The base URL of the org service, in front of which the organization prefix is inserted.
   */
  baseUrl?: string;
  /**
   * Called with false when a request gets no answer from the server (network failure, or a gateway error such as
   * 502/503/504) and with true when one is answered, so the app can tell the user the server is unreachable.
   */
  onConnectionChange?: (reachable: boolean) => void;
}

/**
 * Inserts the organization prefix right behind the base URL: `{baseUrl}/organization/my` becomes
 * `{baseUrl}/v/{slug}/organization/my`. Without a slug, or for a URL outside the base URL, the URL stays as it is.
 */
export function withOrganizationPrefix(url: string, baseUrl: string | undefined, slug: string | undefined): string {
  if (!slug || !baseUrl) {
    return url;
  }
  const base = baseUrl.replace(/\/+$/, '');
  if (!url.startsWith(base + '/')) {
    return url;
  }
  return base + ORGANIZATION_PATH_PREFIX + encodeURIComponent(slug) + url.slice(base.length);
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
    init.headers = {
      ...init.headers,
      ...(token && { Authorization: `Bearer ${token}` }),
    };

    let response = await this.send(url, init);

    if (response.status === 401 && this.config.refreshToken) {
      const refreshed = await this.config.refreshToken();
      if (refreshed) {
        // Retry the request with the new token
        const newToken = this.config.getAccessToken?.();
        init.headers = {
          ...init.headers,
          ...(newToken && { Authorization: `Bearer ${newToken}` }),
        };
        response = await this.send(url, init);
      }
    }

    return response;
  }

  private async send(url: string, init: RequestInit): Promise<Response> {
    let response: Response;
    try {
      response = await fetch(this.urlFor(url), init);
    } catch (error) {
      this.config.onConnectionChange?.(false);
      throw error;
    }
    this.config.onConnectionChange?.(![502, 503, 504].includes(response.status));
    return response;
  }

  /** Read per call, so a switch of the organization applies to the next request (and to a retry). */
  private urlFor(url: string): string {
    return withOrganizationPrefix(url, this.config.baseUrl, this.config.getOrganizationSlug?.());
  }
}
