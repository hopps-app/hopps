package app.hopps.document.api;

import app.hopps.document.domain.DocumentChangedEvent;
import app.hopps.document.service.DocumentChangeBroadcaster;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.keycloak.client.KeycloakTestClient;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import io.quarkus.websockets.next.OpenConnections;
import io.quarkus.websockets.next.WebSocketClientConnection;
import io.vertx.core.http.UpgradeRejectedException;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.LongPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The document-change WebSocket authenticates its upgrade with the token the browser carries in a subprotocol, acts in
 * the organization of the path prefix (or the member's default) and only passes on changes of that organization.
 * <p>
 * The test logs in as the Keycloak Dev Services user alice, who is linked to Emanuel (gruenes-herz-ev only) for these
 * tests. No {@code @TestSecurity}: that would authenticate every request, also one without a token.
 */
@QuarkusTest
class DocumentEventSocketTest {

    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
    private static final String EMANUEL_EMAIL = "emanuel_urban@domain.none";
    /** Protocol the server selects; the browser needs one it offered. */
    private static final String BEARER_TOKEN_CARRIER = "bearer-token-carrier";

    @TestHTTPResource("/")
    URI baseUri;

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    @Inject
    DocumentChangeBroadcaster broadcaster;

    @Inject
    OpenConnections openConnections;

    private final KeycloakTestClient keycloak = new KeycloakTestClient();
    private final List<WebSocketClientConnection> connections = new ArrayList<>();

    private String token;
    private long gruenesHerz;
    private long kaeltekrieger;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        token = keycloak.getAccessToken("alice");
        String subject = subjectOf(token);
        QuarkusTransaction.requiringNew().run(() -> {
            // Only Emanuel may stand for the login, whatever ids the test data use.
            memberRepository.update("keycloakId = null where keycloakId = ?1", subject);
            memberRepository.findByEmail(EMANUEL_EMAIL).setKeycloakId(subject);
        });
        gruenesHerz = organizationId(GRUENES_HERZ);
        kaeltekrieger = organizationId(KAELTEKRIEGER);
    }

    @AfterEach
    void closeConnections() {
        connections.forEach(connection -> {
            if (connection.isOpen()) {
                connection.closeAndAwait();
            }
        });
        // So the next test counts only its own connections.
        awaitServerSide(count -> count == 0, "the server still holds connections of the test");
    }

    @Test
    void upgradeWithoutTokenIsRejected() {
        assertRejected(401, () -> BasicWebSocketConnector.create()
                .baseUri(baseUri)
                .path("/ws/documents")
                .connectAndAwait());
        assertRejected(401, () -> BasicWebSocketConnector.create()
                .baseUri(baseUri)
                .path("/v/" + GRUENES_HERZ + "/ws/documents")
                .connectAndAwait());
        // The subprotocol the SPA offers alone, without the token, does not authenticate either.
        assertRejected(401, () -> BasicWebSocketConnector.create()
                .baseUri(baseUri)
                .path("/ws/documents")
                .addSubprotocol(BEARER_TOKEN_CARRIER)
                .connectAndAwait());
    }

    @Test
    void upgradeWithInvalidTokenIsRejected() {
        assertRejected(401, () -> connect("/v/" + GRUENES_HERZ + "/ws/documents", "not-a-token"));
    }

    @Test
    void ownOrganizationReceivesOnlyItsOwnChanges() throws InterruptedException {
        List<String> messages = new CopyOnWriteArrayList<>();
        connect("/v/" + GRUENES_HERZ + "/ws/documents", token, messages);

        // Sent one after the other over the same connection: once the own change has arrived, a foreign one sent
        // before it would have arrived too.
        broadcaster.onDocumentChanged(new DocumentChangedEvent(41L, kaeltekrieger));
        broadcaster.onDocumentChanged(new DocumentChangedEvent(42L, gruenesHerz));

        awaitMessages(messages, 1);
        assertEquals(List.of("{\"documentId\":42,\"organizationId\":" + gruenesHerz + "}"), messages);
    }

    @Test
    void withoutPrefixTheMembersOrganizationApplies() throws InterruptedException {
        List<String> messages = new CopyOnWriteArrayList<>();
        connect("/ws/documents", token, messages);

        broadcaster.onDocumentChanged(new DocumentChangedEvent(41L, kaeltekrieger));
        broadcaster.onDocumentChanged(new DocumentChangedEvent(42L, gruenesHerz));

        awaitMessages(messages, 1);
        assertEquals(List.of("{\"documentId\":42,\"organizationId\":" + gruenesHerz + "}"), messages);
    }

    @Test
    void organizationHeaderOfTheClientIsIgnored() throws InterruptedException {
        List<String> messages = new CopyOnWriteArrayList<>();
        WebSocketClientConnection connection = BasicWebSocketConnector.create()
                .baseUri(baseUri)
                .path("/ws/documents")
                // Only the path prefix names the organization; the header it is passed on in is set by the server.
                .addHeader("X-Hopps-Requested-Organization", KAELTEKRIEGER)
                .addSubprotocol(BEARER_TOKEN_CARRIER)
                .addSubprotocol(tokenSubprotocol(token))
                .onTextMessage((c, message) -> messages.add(message))
                .connectAndAwait();
        connections.add(connection);
        awaitServerSideConnections();

        broadcaster.onDocumentChanged(new DocumentChangedEvent(42L, gruenesHerz));

        awaitMessages(messages, 1);
        assertEquals(List.of("{\"documentId\":42,\"organizationId\":" + gruenesHerz + "}"), messages);
    }

    @Test
    void foreignOrUnknownPrefixIsRejected() {
        assertRejected(403, () -> connect("/v/" + KAELTEKRIEGER + "/ws/documents", token));
        assertRejected(403, () -> connect("/v/no-such-organization/ws/documents", token));
    }

    /** The upgrade is answered with the given HTTP status instead of switching protocols. */
    private static void assertRejected(int status, Executable connect) {
        Throwable failure = assertThrows(Throwable.class, connect);
        Throwable cause = failure;
        while (cause != null && !(cause instanceof UpgradeRejectedException)) {
            cause = cause.getCause();
        }
        if (cause == null) {
            fail("expected the upgrade to be rejected with " + status, failure);
        }
        assertEquals(status, ((UpgradeRejectedException) cause).getStatus());
    }

    private void connect(String path, String accessToken) {
        connect(path, accessToken, new CopyOnWriteArrayList<>());
    }

    /** Connects the way the SPA does: the token travels in the subprotocol, URL-encoded as a browser requires. */
    private void connect(String path, String accessToken, List<String> messages) {
        WebSocketClientConnection connection = BasicWebSocketConnector.create()
                .baseUri(baseUri)
                .path(path)
                .addSubprotocol(BEARER_TOKEN_CARRIER)
                .addSubprotocol(tokenSubprotocol(accessToken))
                .onTextMessage((c, message) -> messages.add(message))
                .connectAndAwait();
        connections.add(connection);
        assertEquals(BEARER_TOKEN_CARRIER, connection.subprotocol());
        awaitServerSideConnections();
    }

    /**
     * The client may see the upgrade completed before the server has registered the connection; a change broadcast in
     * between would not reach it.
     */
    private void awaitServerSideConnections() {
        long open = connections.stream().filter(WebSocketClientConnection::isOpen).count();
        awaitServerSide(count -> count >= open, "the server has not registered the connection");
    }

    private void awaitServerSide(LongPredicate condition, String message) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.test(serverSideConnections()) && System.nanoTime() < deadline) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        assertTrue(condition.test(serverSideConnections()), message);
    }

    private long serverSideConnections() {
        return openConnections.findByEndpointId(DocumentEventSocket.ENDPOINT_ID).size();
    }

    /** {@code quarkus-http-upgrade#Authorization#Bearer%20<token>}: a browser accepts no space in a subprotocol. */
    private static String tokenSubprotocol(String accessToken) {
        return "quarkus-http-upgrade#Authorization#"
                + URLEncoder.encode("Bearer " + accessToken, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static void awaitMessages(List<String> messages, int count) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (messages.size() < count && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(messages.size() >= count, "expected " + count + " message(s), got " + messages);
    }

    private long organizationId(String slug) {
        return QuarkusTransaction.requiringNew().call(() -> organizationRepository.findBySlug(slug).getId());
    }

    private static String subjectOf(String jwt) {
        String payload = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        int key = payload.indexOf("\"sub\":\"");
        int start = key + "\"sub\":\"".length();
        return payload.substring(start, payload.indexOf('"', start));
    }
}
