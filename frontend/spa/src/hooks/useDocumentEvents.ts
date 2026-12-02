import { ORGANIZATION_PATH_PREFIX } from '@hopps/api-client';
import { useEffect, useRef } from 'react';

import authService from '@/services/auth/auth.service';
import { organizationSelection } from '@/services/organizationSelection';

export interface DocumentChangeMessage {
    documentId: number;
    organizationId: number | null;
}

/** The subprotocol the server selects; the browser only accepts a protocol it offered. */
const BEARER_TOKEN_CARRIER = 'bearer-token-carrier';
/** Quarkus turns `quarkus-http-upgrade#{header}#{value}` into a header of the upgrade request before authentication. */
const AUTHORIZATION_SUBPROTOCOL = 'quarkus-http-upgrade#Authorization#';

/**
 * Derives the WebSocket URL for the document-change channel from the configured API base URL. Absolute http(s) bases
 * become ws(s); a relative base (e.g. "/api" behind a proxy) falls back to the current page origin. Like the api-client,
 * the selected organization goes into the path (`/v/{slug}/ws/documents`), so the socket only receives that
 * organization's changes; without a selection the backend picks the member's organization.
 */
export function documentSocketUrl(apiBase: string | undefined, page: { protocol: string; host: string }, slug: string | undefined): string {
    const prefix = slug ? ORGANIZATION_PATH_PREFIX + encodeURIComponent(slug) : '';
    if (apiBase && /^https?:\/\//i.test(apiBase)) {
        return apiBase.replace(/^http/i, 'ws').replace(/\/+$/, '') + prefix + '/ws/documents';
    }
    const proto = page.protocol === 'https:' ? 'wss' : 'ws';
    return `${proto}://${page.host}${prefix}/ws/documents`;
}

/**
 * A browser cannot set the Authorization header on a WebSocket upgrade, so the token travels as a subprotocol. A
 * subprotocol may not contain a space, hence the URL-encoded value, which the server decodes.
 */
export function documentSocketProtocols(token: string): string[] {
    return [BEARER_TOKEN_CARRIER, AUTHORIZATION_SUBPROTOCOL + encodeURIComponent(`Bearer ${token}`)];
}

/**
 * Subscribes to backend document-change notifications of the selected organization. The callback fires for every change
 * with the affected document ID; the socket reconnects automatically with a short backoff, then with the current token.
 * The caller decides what to reload — we always reload the whole list.
 */
export function useDocumentEvents(onChange: (msg: DocumentChangeMessage) => void) {
    const onChangeRef = useRef(onChange);
    onChangeRef.current = onChange;

    useEffect(() => {
        let socket: WebSocket | null = null;
        let reconnectTimer: ReturnType<typeof setTimeout> | null = null;
        let closed = false;

        const scheduleReconnect = () => {
            if (closed || reconnectTimer) return;
            reconnectTimer = setTimeout(() => {
                reconnectTimer = null;
                connect();
            }, 3000);
        };

        const connect = () => {
            if (closed) return;
            // Read on every (re)connect, so a renewed token and a switched organization take effect.
            const token = authService.getAuthToken();
            if (!token) {
                scheduleReconnect();
                return;
            }
            try {
                socket = new WebSocket(
                    documentSocketUrl(import.meta.env.VITE_API_ORG_URL as string | undefined, window.location, organizationSelection.get()),
                    documentSocketProtocols(token)
                );
            } catch {
                scheduleReconnect();
                return;
            }
            socket.onmessage = (e) => {
                try {
                    const msg = JSON.parse(e.data) as DocumentChangeMessage;
                    if (msg && typeof msg.documentId === 'number') {
                        onChangeRef.current(msg);
                    }
                } catch {
                    /* ignore malformed messages */
                }
            };
            socket.onclose = () => {
                if (!closed) scheduleReconnect();
            };
            socket.onerror = () => {
                socket?.close();
            };
        };

        connect();

        return () => {
            closed = true;
            if (reconnectTimer) clearTimeout(reconnectTimer);
            socket?.close();
        };
    }, []);
}
