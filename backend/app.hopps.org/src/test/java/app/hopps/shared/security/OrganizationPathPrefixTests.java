package app.hopps.shared.security;

import app.hopps.bommel.repository.BommelRepository;
import app.hopps.document.repository.DocumentRepository;
import app.hopps.document.service.DocumentAnalysisService;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.repository.TransactionRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A request names the organization it acts in with the path prefix {@code /v/{slug}}, in front of the usual path. The
 * prefixed path must get exactly the same treatment as the plain one: HTTP permission policies, permission checkers and
 * resource matching all see the path without the prefix.
 * <p>
 * Emanuel (member 2) is the owner of gruenes-herz-ev in the testdata; here he additionally becomes a viewer in
 * buehnefrei-ev. He has no membership in kaeltekrieger.
 */
@QuarkusTest
class OrganizationPathPrefixTests {

    static final String EMANUEL = "00000000-0000-0000-0000-000000000002";
    private static final String EMANUEL_EMAIL = "emanuel_urban@domain.none";

    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String BUEHNEFREI = "buehnefrei-ev";
    private static final String KAELTEKRIEGER = "kaeltekrieger";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    @Inject
    TransactionRepository transactionRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    DocumentRepository documentRepository;

    /** Receipts are uploaded with the default analyze=true; the analysis itself is not part of these tests. */
    @InjectMock
    DocumentAnalysisService analysisService;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Member emanuel = memberRepository.findByKeycloakId(EMANUEL);
            emanuel.addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER);
        });
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixSelectsOrganization() {
        given().get("/v/" + BUEHNEFREI + "/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));

        given().get("/v/" + GRUENES_HERZ + "/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixWithoutAccessIsForbidden() {
        given().get("/v/" + KAELTEKRIEGER + "/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));

        given().get("/v/gibt-es-nicht/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));

        // A permission-protected endpoint denies before it runs: no transactions of any organization.
        String body = given().queryParam("size", 500)
                .get("/v/" + KAELTEKRIEGER + "/transactions")
                .then()
                .statusCode(403)
                .extract()
                .asString();
        assertFalse(body.contains("\"total\""), "403 must not carry transactions: " + body);
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void permissionsFollowThePrefix() {
        // Owner in gruenes-herz-ev, but only a viewer in buehnefrei-ev.
        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"slug\":\"buehnefrei-ev\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .put("/v/" + BUEHNEFREI + "/organization/my")
                .then()
                .statusCode(403);
        assertEquals("Theatervereine Bühnefrei e.V.", organizationRepository.findBySlug(BUEHNEFREI).getName());

        given().get("/v/" + BUEHNEFREI + "/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", hasItem("VIEW_BOOKKEEPING"))
                .body("$", not(hasItem("MANAGE_ORGANIZATION")));

        given().get("/v/" + GRUENES_HERZ + "/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", hasItem("MANAGE_ORGANIZATION"));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixedListIsScoped() {
        Long buehnefreiTransaction = QuarkusTransaction.requiringNew()
                .call(() -> transactionRepository.find("organization.slug", BUEHNEFREI)
                        .firstResult()
                        .getId());
        Long gruenesHerzTransaction = QuarkusTransaction.requiringNew()
                .call(() -> createTransaction(organizationRepository.findBySlug(GRUENES_HERZ)));

        List<Integer> buehnefreiIds = given().queryParam("size", 500)
                .get("/v/" + BUEHNEFREI + "/transactions")
                .then()
                .statusCode(200)
                .body("id", hasItem(buehnefreiTransaction.intValue()))
                .body("id", not(hasItem(gruenesHerzTransaction.intValue())))
                .extract()
                .path("id");

        given().queryParam("size", 500)
                .get("/v/" + GRUENES_HERZ + "/transactions")
                .then()
                .statusCode(200)
                .body("id", hasItem(gruenesHerzTransaction.intValue()))
                .body("id", not(hasItem(buehnefreiTransaction.intValue())));

        assertTrue(buehnefreiIds.size() > 1, "buehnefrei-ev should list its testdata transactions");

        // The query string survives the prefix: size=1 cuts the list to exactly one transaction.
        given().queryParam("size", 1)
                .get("/v/" + BUEHNEFREI + "/transactions")
                .then()
                .statusCode(200)
                .body("size()", is(1));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixedRequestCarriesItsBody() {
        long ownBommel = QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.getRootBommel(organizationRepository.findBySlug(GRUENES_HERZ).getId())
                        .orElseThrow().id);

        given().contentType(JSON)
                .body("{\"name\":\"Mit Präfix\",\"total\":12.50,\"bommelId\":" + ownBommel + "}")
                .post("/v/" + GRUENES_HERZ + "/transactions")
                .then()
                .statusCode(201)
                .body("bommelId", is((int) ownBommel));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixedReceiptUploadAndDownload() throws IOException {
        byte[] pdf = receiptPdf();

        // Multipart upload, as the SPA sends a receipt.
        int documentId = given().contentType(MediaType.MULTIPART_FORM_DATA)
                .multiPart("file", "Beleg.pdf", pdf, "application/pdf")
                .post("/v/" + GRUENES_HERZ + "/documents")
                .then()
                .statusCode(201)
                .body("fileName", is("Beleg.pdf"))
                .extract()
                .path("id");
        assertEquals(GRUENES_HERZ, QuarkusTransaction.requiringNew()
                .call(() -> documentRepository.findById((long) documentId).getOrganization().getSlug()));

        // Binary download through the prefix.
        byte[] downloaded = given().get("/v/" + GRUENES_HERZ + "/documents/{id}/file", documentId)
                .then()
                .statusCode(200)
                .header("Content-Type", is("application/pdf"))
                .extract()
                .asByteArray();
        assertArrayEquals(pdf, downloaded);

        // In another organization the receipt does not exist.
        given().get("/v/" + BUEHNEFREI + "/documents/{id}/file", documentId).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixedReceiptUploadFollowsThePermissionsOfThatOrganization() throws IOException {
        // Only a viewer in buehnefrei-ev: no upload there, and nothing stored.
        given().contentType(MediaType.MULTIPART_FORM_DATA)
                .multiPart("file", "Beleg.pdf", receiptPdf(), "application/pdf")
                .post("/v/" + BUEHNEFREI + "/documents")
                .then()
                .statusCode(403);
        assertEquals(0L,
                QuarkusTransaction.requiringNew().call(() -> documentRepository.count("fileName", "Beleg.pdf")));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void headerIsIgnored() {
        given().header("X-Hopps-Organization", BUEHNEFREI)
                .get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void withoutPrefixFallsBackToOldestMembership() {
        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    void unprefixedPublicEndpointsStillWork() {
        given().get("/instance").then().statusCode(200);
        given().get("/health").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = EMANUEL_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = EMANUEL))
    void prefixedUnknownPathIsNotFound() {
        given().get("/v/" + BUEHNEFREI + "/gibtsnicht").then().statusCode(404);
        // The prefix is taken once: a second one is an ordinary, unknown path.
        given().get("/v/" + GRUENES_HERZ + "/v/" + BUEHNEFREI + "/organization/my").then().statusCode(404);
    }

    @Test
    void prefixedRequestNeedsLogin() {
        given().get("/v/" + BUEHNEFREI + "/transactions").then().statusCode(401);
        given().get("/v/" + BUEHNEFREI + "/organization/my").then().statusCode(401);
    }

    @Test
    void prefixedPublicEndpointStaysPublic() {
        // Same policy as without the prefix: /instance is public.
        given().get("/v/" + BUEHNEFREI + "/instance").then().statusCode(200);
    }

    private byte[] receiptPdf() throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("ZUGFeRD.pdf")) {
            assertNotNull(in);
            return in.readAllBytes();
        }
    }

    private Long createTransaction(Organization organization) {
        Transaction transaction = new Transaction();
        transaction.setOrganization(organization);
        transaction.setCreatedBy(EMANUEL_EMAIL);
        transaction.setName("Spende Grünes Herz");
        transaction.setTotal(new BigDecimal("42.00"));
        transaction.setCurrencyCode("EUR");
        transactionRepository.persist(transaction);
        return transaction.getId();
    }
}
