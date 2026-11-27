package app.hopps.shared.security;

import app.hopps.bommel.repository.BommelRepository;
import app.hopps.document.domain.AnalysisStatus;
import app.hopps.document.domain.Document;
import app.hopps.document.domain.DocumentStatus;
import app.hopps.document.repository.DocumentRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.repository.TransactionRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A member of several organizations picks the one a request acts in through the {@value RequestedOrganization#HEADER}
 * header; without it, the last selected or else the oldest membership applies.
 * <p>
 * Emanuel (member 2) is the owner of gruenes-herz-ev in the testdata; here he additionally becomes a viewer in
 * buehnefrei-ev.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = OrganizationSwitchingTests.EMANUEL))
class OrganizationSwitchingTests {

    static final String EMANUEL = "00000000-0000-0000-0000-000000000002";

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
    DocumentRepository documentRepository;

    @Inject
    BommelRepository bommelRepository;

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
    void headerSelectsOrganization() {
        given().header(RequestedOrganization.HEADER, BUEHNEFREI)
                .get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));
    }

    @Test
    void withoutHeaderFallsBackToOldestMembership() {
        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    void unknownOrForeignSlugIsForbidden() {
        given().header(RequestedOrganization.HEADER, KAELTEKRIEGER)
                .get("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));

        given().header(RequestedOrganization.HEADER, "gibt-es-nicht")
                .get("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
    }

    @Test
    void permissionsFollowTheRequestedOrganization() {
        // Owner in gruenes-herz-ev, but only a viewer in buehnefrei-ev.
        given().header(RequestedOrganization.HEADER, BUEHNEFREI)
                .contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"slug\":\"buehnefrei-ev\",\"type\":\"EINGETRAGENER_VEREIN\"}")
                .put("/organization/my")
                .then()
                .statusCode(403);
        assertEquals("Theatervereine Bühnefrei e.V.", organizationRepository.findBySlug(BUEHNEFREI).getName());

        given().header(RequestedOrganization.HEADER, BUEHNEFREI)
                .get("/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", hasItem("VIEW_BOOKKEEPING"))
                .body("$", not(hasItem("MANAGE_ORGANIZATION")));

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .get("/organization/my/permissions")
                .then()
                .statusCode(200)
                .body("$", hasItem("MANAGE_ORGANIZATION"));
    }

    @Test
    void headerWinsOverStoredSelection() {
        storeLastOrganization(BUEHNEFREI);

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));

        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));
    }

    @Test
    void storedSelectionWithoutMembershipFallsBack() {
        storeLastOrganization(KAELTEKRIEGER);

        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    void repositoriesScopeToRequestedOrganization() {
        Long buehnefreiTransaction = QuarkusTransaction.requiringNew()
                .call(() -> transactionRepository.find("organization.slug", BUEHNEFREI)
                        .firstResult()
                        .getId());
        Long gruenesHerzTransaction = QuarkusTransaction.requiringNew()
                .call(() -> createTransaction(organizationRepository.findBySlug(GRUENES_HERZ)));

        List<Integer> buehnefreiIds = given().header(RequestedOrganization.HEADER, BUEHNEFREI)
                .queryParam("size", 500)
                .get("/transactions")
                .then()
                .statusCode(200)
                .body("id", hasItem(buehnefreiTransaction.intValue()))
                .body("id", not(hasItem(gruenesHerzTransaction.intValue())))
                .extract()
                .path("id");

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .queryParam("size", 500)
                .get("/transactions")
                .then()
                .statusCode(200)
                .body("id", hasItem(gruenesHerzTransaction.intValue()))
                .body("id", not(hasItem(buehnefreiTransaction.intValue())));

        // Guards against a vacuous pass: buehnefrei-ev has several transactions in the testdata.
        assertTrue(buehnefreiIds.size() > 1, "buehnefrei-ev should list its testdata transactions");
    }

    @Test
    void listsAllOrganizationsOfTheMember() {
        given().get("/member/me/organizations")
                .then()
                .statusCode(200)
                // Sorted by name: "Grünes Herz e.V." before "Theatervereine Bühnefrei e.V.".
                .body("slug", contains(GRUENES_HERZ, BUEHNEFREI))
                .body("find { it.slug == 'buehnefrei-ev' }.role", is("VIEWER"))
                .body("find { it.slug == 'gruenes-herz-ev' }.current", is(true))
                .body("find { it.slug == 'buehnefrei-ev' }.current", is(false));
    }

    @Test
    void sortsUmlautsTheGermanWay() {
        QuarkusTransaction.requiringNew()
                .run(() -> organizationRepository.findBySlug(GRUENES_HERZ).setName("Ärztehilfe e.V."));

        // A plain case-insensitive comparison would put "Ä" after "T".
        given().get("/member/me/organizations")
                .then()
                .statusCode(200)
                .body("name", contains("Ärztehilfe e.V.", "Theatervereine Bühnefrei e.V."));
    }

    @Test
    void storesTheCurrentOrganization() {
        given().contentType(JSON)
                .body("{\"slug\":\"buehnefrei-ev\"}")
                .put("/member/me/current-organization")
                .then()
                .statusCode(204);

        given().get("/organization/my")
                .then()
                .body("slug", is(BUEHNEFREI));
    }

    @Test
    void refusesToStoreAForeignOrganization() {
        given().contentType(JSON)
                .body("{\"slug\":\"kaeltekrieger\"}")
                .put("/member/me/current-organization")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
    }

    @Test
    void showsAnyAccessibleOrganizationBySlug() {
        given().get("/organization/buehnefrei-ev").then().statusCode(200);
        given().get("/organization/kaeltekrieger").then().statusCode(404);
    }

    @Test
    void foreignSlugOnAPermissionProtectedEndpointIsForbidden() {
        // The permission check denies before the endpoint runs (plain 403 from Quarkus), so neither the foreign nor
        // the default organization's transactions are listed.
        String body = given().header(RequestedOrganization.HEADER, KAELTEKRIEGER)
                .queryParam("size", 500)
                .get("/transactions")
                .then()
                .statusCode(403)
                .extract()
                .asString();
        assertFalse(body.contains("\"total\""), "403 must not carry transactions: " + body);
    }

    @Test
    void refusesToCreateATransactionInAForeignBommel() {
        long foreignBommel = rootBommelId(BUEHNEFREI);

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .contentType(JSON)
                .body("{\"name\":\"Fremder Bommel\",\"total\":12.50,\"bommelId\":" + foreignBommel + "}")
                .post("/transactions")
                .then()
                .statusCode(400);

        assertEquals(0L, QuarkusTransaction.requiringNew()
                .call(() -> transactionRepository.count("name", "Fremder Bommel")));
    }

    @Test
    void refusesToMoveATransactionIntoAForeignBommel() {
        long foreignBommel = rootBommelId(BUEHNEFREI);
        Long transactionId = QuarkusTransaction.requiringNew()
                .call(() -> createTransaction(organizationRepository.findBySlug(GRUENES_HERZ)));

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .contentType(JSON)
                .body("{\"total\":42.00,\"bommelId\":" + foreignBommel + "}")
                .patch("/transactions/" + transactionId)
                .then()
                .statusCode(400);

        assertNull(QuarkusTransaction.requiringNew()
                .call(() -> transactionRepository.findById(transactionId).getBommel()));
    }

    @Test
    void refusesToMoveADocumentIntoAForeignBommel() {
        long foreignBommel = rootBommelId(BUEHNEFREI);
        Long documentId = QuarkusTransaction.requiringNew()
                .call(() -> createDocument(organizationRepository.findBySlug(GRUENES_HERZ)));

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .contentType(JSON)
                .body("{\"bommelId\":" + foreignBommel + "}")
                .patch("/documents/" + documentId)
                .then()
                .statusCode(400);

        assertNull(QuarkusTransaction.requiringNew()
                .call(() -> documentRepository.findById(documentId).getBommel()));
    }

    @Test
    void acceptsABommelOfTheOwnOrganization() {
        long ownBommel = rootBommelId(GRUENES_HERZ);

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .contentType(JSON)
                .body("{\"name\":\"Eigener Bommel\",\"total\":12.50,\"bommelId\":" + ownBommel + "}")
                .post("/transactions")
                .then()
                .statusCode(201)
                .body("bommelId", is((int) ownBommel));
    }

    @Test
    void deletedOrganizationLeavesTheOtherMembershipsUsable() {
        softDelete(GRUENES_HERZ);

        given().header(RequestedOrganization.HEADER, BUEHNEFREI)
                .get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));

        // Without a header the oldest membership would be the deleted one.
        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(BUEHNEFREI));

        given().get("/member/me/organizations")
                .then()
                .statusCode(200)
                .body("slug", contains(BUEHNEFREI));

        given().header(RequestedOrganization.HEADER, GRUENES_HERZ)
                .get("/organization/my")
                .then()
                .statusCode(403)
                .body("code", is(OrganizationNotAccessibleException.CODE));
    }

    @Test
    void storedSelectionOfADeletedOrganizationFallsBack() {
        storeLastOrganization(BUEHNEFREI);
        softDelete(BUEHNEFREI);

        given().get("/organization/my")
                .then()
                .statusCode(200)
                .body("slug", is(GRUENES_HERZ));
    }

    @Test
    void refusesToStoreAnEmptySelection() {
        given().contentType(JSON)
                .put("/member/me/current-organization")
                .then()
                .statusCode(400);
    }

    private Long createTransaction(Organization organization) {
        Transaction transaction = new Transaction();
        transaction.setOrganization(organization);
        transaction.setCreatedBy("emanuel_urban@domain.none");
        transaction.setName("Spende Grünes Herz");
        transaction.setTotal(new BigDecimal("42.00"));
        transaction.setCurrencyCode("EUR");
        transactionRepository.persist(transaction);
        return transaction.getId();
    }

    private Long createDocument(Organization organization) {
        Document document = new Document();
        document.setOrganization(organization);
        document.setDocumentStatus(DocumentStatus.ANALYZED);
        document.setAnalysisStatus(AnalysisStatus.COMPLETED);
        document.setUploadedBy("emanuel_urban@domain.none");
        documentRepository.persist(document);
        return document.getId();
    }

    private long rootBommelId(String slug) {
        return QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.getRootBommel(organizationRepository.findBySlug(slug).getId())
                        .orElseThrow().id);
    }

    /** Soft-deletes the organization the way {@code AdminOrganizationResource#delete} does. */
    private void softDelete(String slug) {
        QuarkusTransaction.requiringNew()
                .run(() -> organizationRepository.findBySlug(slug).setDeletedAt(Instant.now()));
    }

    private void storeLastOrganization(String slug) {
        QuarkusTransaction.requiringNew().run(() -> {
            Member emanuel = memberRepository.findByKeycloakId(EMANUEL);
            emanuel.setLastOrganization(organizationRepository.findBySlug(slug));
        });
    }
}
