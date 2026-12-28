import { AuthenticatedHttpClient, Hoppler } from '@hopps/api-client';

import { hopplerUrl } from '@/lib/hopplerUrl';
import authService from '@/services/auth/auth.service';

/** The client of the chatbot service (Hoppler) for the logged-in person, or `undefined` when the assistant is off. */
export function createHopplerClient(): Hoppler.Client | undefined {
    const url = hopplerUrl();
    if (!url) {
        return undefined;
    }
    // A relative address (`/chatbot` behind a proxy) needs the origin, the generated client wants a full base URL.
    const baseUrl = url.startsWith('/') ? `${location.origin}${url}` : url;
    const http = new AuthenticatedHttpClient({
        getAccessToken: () => authService.getAuthToken(),
        refreshToken: () => authService.refreshToken(),
    });
    return new Hoppler.Client(baseUrl, http);
}
