package app.hopps.document.api;

import app.hopps.document.service.DocumentEventSubscriptions;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * WebSocket endpoint the frontend connects to in order to receive live document-change notifications of one
 * organization. The endpoint itself only keeps the connection open; messages are pushed by
 * {@code DocumentChangeBroadcaster}, only to the connections of the changed document's organization. The payload
 * carries the changed document ID (and organization ID) — the frontend always reloads the full list via the
 * authenticated REST API in response.
 * <p>
 * The upgrade needs a valid token. Browsers cannot set the Authorization header on it, so the SPA sends the token in
 * the subprotocol {@code quarkus-http-upgrade#Authorization#Bearer%20<token>} (turned into the header by Quarkus, see
 * {@code quarkus.websockets-next.server.propagate-subprotocol-headers}) next to {@code bearer-token-carrier}, which the
 * server selects. The organization comes from the path prefix ({@code /v/{slug}/ws/documents}) or the member's default
 * and is decided by {@link DocumentEventUpgradeCheck} before the upgrade.
 */
@WebSocket(path = "/ws/documents", endpointId = DocumentEventSocket.ENDPOINT_ID)
public class DocumentEventSocket {

    static final String ENDPOINT_ID = "document-events";

    private static final Logger LOG = LoggerFactory.getLogger(DocumentEventSocket.class);

    @OnOpen
    public void onOpen(WebSocketConnection connection) {
        LOG.debug("Document WebSocket opened: {} (organization {})", connection.id(),
                connection.userData().get(DocumentEventSubscriptions.ORGANIZATION_ID));
    }

    @OnClose
    public void onClose(WebSocketConnection connection) {
        LOG.debug("Document WebSocket closed: {}", connection.id());
    }
}
