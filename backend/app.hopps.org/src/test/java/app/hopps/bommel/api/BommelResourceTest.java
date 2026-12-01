package app.hopps.bommel.api;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.domain.BommelTestResourceCreator;
import app.hopps.bommel.domain.TreeSearchBommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestHTTPEndpoint(BommelResource.class)
// Alice is the owner of buehnefrei-ev; the bommel endpoints need a membership with the bookkeeping permissions and only
// reach bommels of the organization the request acts in, so the trees are built inside buehnefrei-ev.
@TestSecurity(user = "alice@example.test")
@OidcSecurity(claims = @Claim(key = "sub", value = "eb4123a3-b722-4798-9af5-8957f823657a"))
class BommelResourceTest {

    private static final String ALICES_ORGANIZATION = "buehnefrei-ev";

    @Inject
    BommelRepository bommelRepo;

    @Inject
    OrganizationRepository orgRepo;

    @Inject
    BommelTestResourceCreator resourceCreator;

    /** Top bommel of the tree a test built inside Alice's organization, removed again after the test. */
    private Long createdTop;

    @AfterEach
    void removeCreatedTree() {
        if (createdTop == null) {
            return;
        }
        QuarkusTransaction.requiringNew().run(() -> {
            Bommel top = bommelRepo.findById(createdTop);
            if (top != null) {
                bommelRepo.deleteBommel(top, true);
            }
        });
        createdTop = null;
    }

    private List<Bommel> setupSimpleTree() {
        List<Bommel> bommels = resourceCreator.setupSimpleTreeIn(ALICES_ORGANIZATION);
        createdTop = bommels.getFirst().id;
        return bommels;
    }

    @Test
    @TestTransaction
    void shouldNotFindRootOfAnotherOrganization() {
        Organization organization = resourceCreator.setupOrganization();

        given()
                .when()
                .get("/root/{orgId}", organization.getId())
                .then()
                .statusCode(404)
                .body(is("Bommel not found"));
    }

    @Test
    @TestTransaction
    void createBommelSuccessfully() {
        var bommels = setupSimpleTree();
        var parent = bommels.getLast();
        var initialCount = bommelRepo.count();

        given()
                .body("{ \"name\": \"Test bommel\", \"emoji\": \"\", \"parent\": { \"id\":" + parent.id + "} }")
                .contentType("application/json")
                .when()
                .post()
                .then()
                .statusCode(201)
                .body("id", notNullValue());

        assertEquals(initialCount + 1, bommelRepo.count());
    }

    @Test
    @TestTransaction
    void updateBommelSuccessfully() {
        var bommels = setupSimpleTree();
        var bommel = bommels.getLast();

        given()
                .body("{ \"name\": \"Test bommel\", \"emoji\": \"\" }")
                .contentType("application/json")
                .when()
                .put("/{id}", bommel.id)
                .then()
                .statusCode(200)
                .body("id", is(bommel.id.intValue()))
                .and()
                .body("name", is("Test bommel"))
                .and()
                .body("parent.id", is(bommel.getParent().id.intValue()))
                .and()
                .body("parent.parent", is(nullValue()));

        var updatedBommel = bommelRepo.findById(bommel.id);
        bommelRepo.getEntityManager().refresh(updatedBommel);

        assertEquals("Test bommel", updatedBommel.getName());
    }

    @Test
    @TestTransaction
    void getBommelSuccessfully() {
        var bommels = setupSimpleTree();
        var bommel = bommels.getLast();

        given()
                .when()
                .get("/{id}", bommel.id)
                .then()
                .statusCode(200)
                .body("id", is(bommel.id.intValue()))
                .and()
                .body("name", is(bommel.getName()))
                .and()
                .body("emoji", is(bommel.getEmoji()))
                .and()
                .body("parent.id", is(bommel.getParent().id.intValue()));
    }

    @Test
    @TestTransaction
    void moveBommelSuccessfully() {
        var bommels = setupSimpleTree();
        var child = bommels.getLast();
        var newParent = bommels.get(2);

        given()
                .when()
                .put("/move/{id}/to/{newParent}", child.id, newParent.id)
                .then()
                .statusCode(200)
                .body("id", is(child.id.intValue()))
                .and()
                .body("parent.id", is(newParent.id.intValue()));

        var updatedChild = bommelRepo.findById(child.id);
        bommelRepo.getEntityManager().refresh(updatedChild);
        assertEquals(newParent.id, updatedChild.getParent().id);
    }

    @Test
    @TestTransaction
    void getChildrenRecursiveReturnsAllChildren() {
        var bommels = setupSimpleTree();
        Bommel root = bommels.getFirst();

        List<TreeSearchBommel> treeSearchChildren = given()
                .when()
                .get("/{id}/children/recursive", root.id)
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("$", TreeSearchBommel.class);

        var children = treeSearchChildren.stream()
                .map(TreeSearchBommel::bommel)
                .toList();

        assertTrue(
                children.stream()
                        .anyMatch(bommel -> Objects.equals(bommel.id, bommels.get(1).id)));

        assertTrue(
                children.stream()
                        .anyMatch(bommel -> Objects.equals(bommel.id, bommels.get(2).id)));

        assertTrue(
                children.stream()
                        .anyMatch(bommel -> Objects.equals(bommel.id, bommels.get(3).id)));
    }

    @Test
    @TestTransaction
    void getChildrenReturnsAllDirectChildren() {
        var bommels = setupSimpleTree();
        Bommel root = bommels.getFirst();

        given()
                .when()
                .get("/{id}/children", root.id)
                .then()
                .statusCode(200)
                .body("size()", is(2))
                .body("id", hasItems(bommels.get(1).id.intValue(), bommels.get(2).id.intValue()));
    }

    @Test
    @TestTransaction
    void deleteBommelSuccessfully() {
        var bommels = setupSimpleTree();
        var bommel = bommels.getLast();
        var initialBommelSize = bommelRepo.count();

        given()
                .when()
                .delete("/{id}", bommel.id)
                .then()
                .statusCode(204);

        assertEquals(initialBommelSize - 1, bommelRepo.count());
    }

    @Test
    @TestTransaction
    void getRootBommelTest() {
        var organization = orgRepo.findBySlug(ALICES_ORGANIZATION); // root bommel id=23 from the testdata

        // Act
        given()
                .when()
                .get("/root/{orgId}", organization.getId())
                .then()
                .statusCode(200)
                .body("id", is(23))
                .body("name", is("Bühnefrei e.V."));
    }

    @Test
    @TestTransaction
    void getRootBommelOfAnotherOrganizationIsNotFound() {
        var organization = orgRepo.findBySlug("gruenes-herz-ev");

        given()
                .when()
                .get("/root/{orgId}", organization.getId())
                .then()
                .statusCode(404)
                .body(is("Bommel not found"));
    }
}
