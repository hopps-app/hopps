package app.hopps.shared.security;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Ids in the path that belong to another organization are answered like unknown ids (404): neither data of the foreign
 * organization is shown nor anything of it changed.
 * <p>
 * Emanuel (member 2) is the owner of gruenes-herz-ev and has no membership in kaeltekrieger, so his requests act in
 * gruenes-herz-ev.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = CrossOrganizationAccessTests.EMANUEL))
class CrossOrganizationAccessTests {

    static final String EMANUEL = "00000000-0000-0000-0000-000000000002";

    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
    /** Member of gruenes-herz-ev only. */
    private static final String OWN_MEMBER_EMAIL = "hartlieb-reuter@xyz.none";
    /** Member of kaeltekrieger only. */
    private static final String FOREIGN_MEMBER_EMAIL = "h1978@company.none";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    MemberRepository memberRepository;

    private long ownOrganization;
    private long foreignOrganization;
    private long ownRoot;
    private long foreignRoot;
    private long ownChild;
    private long foreignChild;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        ownOrganization = organizationId(GRUENES_HERZ);
        foreignOrganization = organizationId(KAELTEKRIEGER);
        ownRoot = rootBommelId(ownOrganization);
        foreignRoot = rootBommelId(foreignOrganization);
        ownChild = firstChildId(ownRoot);
        foreignChild = firstChildId(foreignRoot);
    }

    @Test
    void foreignOrganizationStatisticsAreNotFound() {
        given().get("/statistics/organizations/{orgId}", foreignOrganization)
                .then()
                .statusCode(404);
        given().queryParam("includeDrafts", true)
                .get("/statistics/organizations/{orgId}", foreignOrganization)
                .then()
                .statusCode(404);
    }

    @Test
    void foreignOrganizationBommelStatisticsAreNotFound() {
        given().get("/statistics/organizations/{orgId}/bommels", foreignOrganization)
                .then()
                .statusCode(404);
        given().queryParam("aggregate", true)
                .get("/statistics/organizations/{orgId}/bommels", foreignOrganization)
                .then()
                .statusCode(404);
    }

    @Test
    void foreignBommelStatisticsAreNotFound() {
        given().get("/statistics/bommels/{bommelId}", foreignChild)
                .then()
                .statusCode(404);
        given().queryParam("aggregate", true)
                .get("/statistics/bommels/{bommelId}", foreignRoot)
                .then()
                .statusCode(404);
        // Same answer as for an id that does not exist at all.
        given().get("/statistics/bommels/{bommelId}", 999_999)
                .then()
                .statusCode(404);
    }

    @Test
    void foreignBommelCannotBeReadChangedMovedOrDeleted() {
        String foreignName = bommelName(foreignChild);

        given().get("/bommel/{id}", foreignChild).then().statusCode(404);
        given().get("/bommel/{id}/children", foreignRoot).then().statusCode(404);
        given().get("/bommel/{id}/children/recursive", foreignRoot).then().statusCode(404);

        given().contentType(JSON)
                .body("{\"name\":\"Gekapert\",\"emoji\":\"\"}")
                .put("/bommel/{id}", foreignChild)
                .then()
                .statusCode(404);

        given().put("/bommel/move/{id}/to/{newParentId}", foreignChild, ownRoot).then().statusCode(404);
        given().put("/bommel/move/{id}/to/{newParentId}", ownChild, foreignChild).then().statusCode(404);

        given().queryParam("recursive", true)
                .delete("/bommel/{id}", foreignChild)
                .then()
                .statusCode(404);

        // Nothing of the foreign organization changed, and the own bommel stayed where it was.
        assertEquals(foreignName, bommelName(foreignChild));
        assertEquals(foreignRoot, parentId(foreignChild));
        assertEquals(ownRoot, parentId(ownChild));
    }

    @Test
    void foreignParentCannotReceiveANewBommel() {
        // The parent comes from the request body, so like other ids in bodies it is a bad request.
        given().contentType(JSON)
                .body("{\"name\":\"Eingeschleust\",\"emoji\":\"\",\"parent\":{\"id\":" + foreignRoot + "}}")
                .post("/bommel")
                .then()
                .statusCode(400);

        assertEquals(0L, QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.count("name", "Eingeschleust")));
    }

    @Test
    void foreignRootBommelIsNotFound() {
        given().get("/bommel/root/{orgId}", foreignOrganization)
                .then()
                .statusCode(404);
    }

    @Test
    void foreignOrganizationBommelTreeIsNotFound() {
        given().get("/organizations/{orgId}/bommels", foreignOrganization)
                .then()
                .statusCode(404)
                .body(not(containsString("@")));
        // Same answer as for an organization that does not exist at all.
        given().get("/organizations/{orgId}/bommels", 999_999)
                .then()
                .statusCode(404);
    }

    @Test
    void ownOrganizationBommelTreeIsShown() {
        given().get("/organizations/{orgId}/bommels", ownOrganization)
                .then()
                .statusCode(200)
                .body("bommel.id", hasItem((int) ownRoot))
                .body("bommel.id", hasItem((int) ownChild))
                .body("bommel.id", not(hasItem((int) foreignRoot)))
                .body("bommel.id", not(hasItem((int) foreignChild)));
    }

    @Test
    void foreignMemberCannotBecomeResponsibleForANewBommel() {
        long foreignMember = memberId(FOREIGN_MEMBER_EMAIL);

        given().contentType(JSON)
                .body("{\"name\":\"Fremd verantwortet\",\"emoji\":\"\",\"parent\":{\"id\":" + ownRoot
                        + "},\"responsibleMember\":{\"id\":" + foreignMember + "}}")
                .post("/bommel")
                .then()
                .statusCode(400);

        assertEquals(0L, QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.count("name", "Fremd verantwortet")));
    }

    @Test
    void foreignMemberCannotBecomeResponsibleForAnExistingBommel() {
        long foreignMember = memberId(FOREIGN_MEMBER_EMAIL);
        String nameBefore = bommelName(ownChild);

        given().contentType(JSON)
                .body("{\"name\":\"Fremd verantwortet\",\"emoji\":\"\",\"responsibleMember\":{\"id\":"
                        + foreignMember + "}}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(400);

        assertEquals(nameBefore, bommelName(ownChild));
        assertNull(responsibleMemberId(ownChild));
    }

    @Test
    void unknownMemberCannotBecomeResponsible() {
        given().contentType(JSON)
                .body("{\"name\":\"Niemand\",\"emoji\":\"\",\"responsibleMember\":{\"id\":999999}}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(400);
        assertNull(responsibleMemberId(ownChild));
    }

    @Test
    void ownMemberBecomesResponsibleAndCanBeCleared() {
        long ownMember = memberId(OWN_MEMBER_EMAIL);

        long created = ((Number) given().contentType(JSON)
                .body("{\"name\":\"Eigen verantwortet\",\"emoji\":\"\",\"parent\":{\"id\":" + ownRoot
                        + "},\"responsibleMember\":{\"id\":" + ownMember + "}}")
                .post("/bommel")
                .then()
                .statusCode(201)
                .body("responsibleMember.id", is((int) ownMember))
                .extract()
                .path("id")).longValue();
        assertEquals(ownMember, responsibleMemberId(created));

        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"emoji\":\"\",\"responsibleMember\":{\"id\":" + ownMember
                        + "}}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(200)
                .body("responsibleMember.id", is((int) ownMember));
        assertEquals(ownMember, responsibleMemberId(ownChild));

        // The GET shows the own member that was stored, by id only.
        given().get("/bommel/{id}", ownChild)
                .then()
                .statusCode(200)
                .body("responsibleMember.id", is((int) ownMember))
                .body("responsibleMember.email", is(nullValue()));

        // Without a responsible member (as the SPA sends it) the field is cleared.
        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"emoji\":\"\"}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(200);
        assertNull(responsibleMemberId(ownChild));
    }

    @Test
    void invalidResponsibleMemberIsExplainedTheSameForForeignAndUnknownIds() {
        long foreignMember = memberId(FOREIGN_MEMBER_EMAIL);

        for (long invalidMember : new long[] { foreignMember, 999_999 }) {
            given().contentType(JSON)
                    .body("{\"name\":\"Umbenannt\",\"emoji\":\"\",\"responsibleMember\":{\"id\":" + invalidMember
                            + "}}")
                    .put("/bommel/{id}", ownChild)
                    .then()
                    .statusCode(400)
                    .contentType(ContentType.TEXT)
                    .body(is("Member not found"));
            given().contentType(JSON)
                    .body("{\"name\":\"Neu\",\"emoji\":\"\",\"parent\":{\"id\":" + ownRoot
                            + "},\"responsibleMember\":{\"id\":" + invalidMember + "}}")
                    .post("/bommel")
                    .then()
                    .statusCode(400)
                    .contentType(ContentType.TEXT)
                    .body(is("Member not found"));
        }
    }

    @Test
    void renamingWithTheCurrentResponsibleMemberKeepsIt() {
        long ownMember = memberId(OWN_MEMBER_EMAIL);
        given().contentType(JSON)
                .body("{\"name\":\"Verantwortet\",\"emoji\":\"\",\"responsibleMember\":{\"id\":" + ownMember + "}}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(200);

        // The SPA sends the current responsible member (only its id) along with a new name or emoji.
        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"emoji\":\"star2\",\"responsibleMember\":{\"id\":" + ownMember
                        + "}}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(200)
                .body("name", is("Umbenannt"))
                .body("responsibleMember.id", is((int) ownMember));
        assertEquals(ownMember, responsibleMemberId(ownChild));
    }

    @Test
    void ownOrganizationStillWorks() {
        given().get("/statistics/organizations/{orgId}", ownOrganization)
                .then()
                .statusCode(200);
        given().get("/statistics/organizations/{orgId}/bommels", ownOrganization)
                .then()
                .statusCode(200)
                .body("statistics", hasKey(String.valueOf(ownRoot)))
                .body("statistics", not(hasKey(String.valueOf(foreignRoot))));
        given().get("/statistics/bommels/{bommelId}", ownChild)
                .then()
                .statusCode(200)
                .body("bommelId", is((int) ownChild));

        given().get("/bommel/root/{orgId}", ownOrganization)
                .then()
                .statusCode(200)
                .body("id", is((int) ownRoot));
        given().get("/bommel/{id}", ownChild).then().statusCode(200).body("id", is((int) ownChild));
        given().get("/bommel/{id}/children", ownRoot).then().statusCode(200);
        given().get("/bommel/{id}/children/recursive", ownRoot).then().statusCode(200);

        given().contentType(JSON)
                .body("{\"name\":\"Umbenannt\",\"emoji\":\"\"}")
                .put("/bommel/{id}", ownChild)
                .then()
                .statusCode(200)
                .body("name", is("Umbenannt"));

        long newParent = secondChildId(ownRoot);
        given().put("/bommel/move/{id}/to/{newParentId}", ownChild, newParent)
                .then()
                .statusCode(200)
                .body("parent.id", is((int) newParent));
        assertEquals(newParent, parentId(ownChild));

        given().contentType(JSON)
                .body("{\"name\":\"Neu\",\"emoji\":\"\",\"parent\":{\"id\":" + ownRoot + "}}")
                .post("/bommel")
                .then()
                .statusCode(201);

        given().queryParam("recursive", true)
                .delete("/bommel/{id}", ownChild)
                .then()
                .statusCode(204);
        assertFalse(QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.findByIdOptional(ownChild).isPresent()));
    }

    private long memberId(String email) {
        return QuarkusTransaction.requiringNew().call(() -> memberRepository.findByEmail(email).id);
    }

    private Long responsibleMemberId(long bommelId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            var member = bommelRepository.findById(bommelId).getResponsibleMember();
            return member == null ? null : member.id;
        });
    }

    private long organizationId(String slug) {
        return QuarkusTransaction.requiringNew().call(() -> organizationRepository.findBySlug(slug).getId());
    }

    private long rootBommelId(long organizationId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.getRootBommel(organizationId).orElseThrow().id);
    }

    private long firstChildId(long parentId) {
        return childId(parentId, 0);
    }

    private long secondChildId(long parentId) {
        return childId(parentId, 1);
    }

    private long childId(long parentId, int index) {
        return QuarkusTransaction.requiringNew()
                .call(() -> bommelRepository.find("parent.id = ?1 order by id", parentId)
                        .list()
                        .get(index).id);
    }

    private String bommelName(long id) {
        return QuarkusTransaction.requiringNew().call(() -> bommelRepository.findById(id).getName());
    }

    private long parentId(long id) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Bommel parent = bommelRepository.findById(id).getParent();
            assertNotNull(parent);
            return parent.id;
        });
    }
}
