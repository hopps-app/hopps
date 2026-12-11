package app.hopps.verband;

import app.hopps.category.api.dto.CategoryValueEntry;
import app.hopps.category.domain.CategoryGroup;
import app.hopps.category.domain.CategoryGroupValue;
import app.hopps.category.domain.ExtensionRule;
import app.hopps.category.domain.PresetSource;
import app.hopps.category.repository.CategoryGroupRepository;
import app.hopps.category.repository.CategoryGroupValueRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.domain.OrganizationType;
import app.hopps.organization.model.OrganizationInput;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.bootstrap.TestdataConfig;
import app.hopps.shared.bootstrap.VerbandPresetDataLoader;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.domain.TransactionStatus;
import app.hopps.transaction.repository.TransactionRepository;
import app.hopps.verband.api.dto.AdminVerbandUpdateInput;
import app.hopps.verband.api.dto.VerbandCategoryGroupCreateRequest;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.domain.VerbandCategoryValue;
import app.hopps.verband.domain.VerbandManager;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import app.hopps.verband.service.PresetConflictException;
import app.hopps.verband.service.VerbandAdminService;
import app.hopps.verband.service.VerbandPresetService;
import app.hopps.verband.service.VerbandService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.ExtractableResponse;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

/**
 * Category groups an association presets for every organization below it ({@code /verbaende/{slug}/category-groups}),
 * and how every change is synced into the copies in the organizations.
 * <p>
 * Fixture: association "landesverband-test" (L) with the sub-association "bezirk-test" (B). kaeltekrieger belongs to B,
 * buehnefrei-ev (with its confirmed transactions; Bob is an admin there, Alice became one) belongs to L,
 * gruenes-herz-ev belongs to no association. Mara manages L and is a member nowhere; Annekathrin is a member of
 * kaeltekrieger and manages nothing unless a test appoints her.
 */
@QuarkusTest
@TestSecurity(user = VerbandPresetTests.MARA_EMAIL)
@OidcSecurity(claims = @Claim(key = "sub", value = VerbandPresetTests.MARA_SUB))
class VerbandPresetTests {

    static final String MARA_EMAIL = "mara.manager@example.test";
    static final String MARA_SUB = "00000000-0000-0000-0000-000000000901";
    static final String ANNEKATHRIN_EMAIL = "annekathrinfeldhoff@inter-mail.none";
    static final String ANNEKATHRIN_SUB = "00000000-0000-0000-0000-000000000010";
    static final String BOB_EMAIL = "bob@example.test";
    static final String BOB_SUB = "00000000-0000-0000-0000-000000000023";

    private static final String LANDESVERBAND = "landesverband-test";
    private static final String BEZIRK = "bezirk-test";
    private static final String KAELTEKRIEGER = "kaeltekrieger";
    private static final String BUEHNEFREI = "buehnefrei-ev";
    private static final String GRUENES_HERZ = "gruenes-herz-ev";
    private static final String OBERVERBAND = "oberverband-test";
    private static final String ORTSVERBAND = "ortsverband-test";
    private static final String BEZIRK_SUED = "bezirk-sued-test";

    /** Rule CHILDREN_ONLY: "Verwaltung", "Jugend" with the child "Fußball". */
    private static final String KOSTENSTELLEN = """
            {"name":"Kostenstellen","required":false,"extensionRule":"CHILDREN_ONLY","values":[
              {"value":"Verwaltung"},{"value":"Jugend"},{"value":"Fußball","parent":"Jugend"}]}
            """;

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    MemberRepository memberRepository;

    /** A spy, so a test can tell which associations were locked; it works like the repository otherwise. */
    @InjectSpy
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    CategoryGroupRepository categoryGroupRepository;

    @Inject
    CategoryGroupValueRepository categoryGroupValueRepository;

    @Inject
    TransactionRepository transactionRepository;

    @Inject
    VerbandAdminService verbandAdminService;

    @Inject
    VerbandPresetService verbandPresetService;

    @Inject
    VerbandService verbandService;

    @Inject
    EntityManager entityManager;

    @Inject
    VerbandPresetDataLoader verbandPresetDataLoader;

    private long landesverbandId;
    private long bezirkId;

    @BeforeEach
    void setUp() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();

        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverband = new Verband("Landesverband Test", LANDESVERBAND, null);
            verbandRepository.persist(landesverband);
            Verband bezirk = new Verband("Bezirk Test", BEZIRK, landesverband);
            verbandRepository.persist(bezirk);

            Organization kaeltekrieger = organizationRepository.findBySlug(KAELTEKRIEGER);
            kaeltekrieger.setVerband(bezirk);
            memberRepository.findByEmail("h1978@company.none").changeRole(kaeltekrieger, Role.ADMIN);
            Organization buehnefrei = organizationRepository.findBySlug(BUEHNEFREI);
            buehnefrei.setVerband(landesverband);
            memberRepository.findByEmail("alice@example.test").changeRole(buehnefrei, Role.ADMIN);

            Member mara = new Member();
            mara.setEmail(MARA_EMAIL);
            mara.setFirstName("Mara");
            mara.setLastName("Manager");
            mara.setKeycloakId(MARA_SUB);
            mara.setStatus(MemberStatus.ACTIVE);
            memberRepository.persist(mara);
            verbandManagerRepository.persist(new VerbandManager(landesverband, mara));
            landesverbandId = landesverband.getId();
            bezirkId = bezirk.getId();
        });
    }

    @AfterEach
    void cleanup() {
        // leave an empty database behind, as other test classes expect
        flyway.clean();
        flyway.migrate();
    }

    // --- creating and reading -----------------------------------------------------------------------------------

    @Test
    @DisplayName("a new preset appears in every organization below the association, from the root bommel")
    void createdPresetAppearsBelow() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);

        for (String slug : List.of(KAELTEKRIEGER, BUEHNEFREI)) {
            CategoryGroup copy = copy(slug, "Kostenstellen");
            assertNotNull(copy, slug);
            assertTrue(copy.isPreset());
            assertEquals(PresetSource.VERBAND, copy.getPresetSource());
            assertEquals(ExtensionRule.CHILDREN_ONLY, copy.getExtensionRule());
            Map<String, CategoryGroupValue> values = values(copy.getId());
            assertEquals(3, values.size());
            assertTrue(values.values().stream().allMatch(v -> v.isPreset() && v.getSourceValueId() != null));
            assertEquals("Jugend", values.get("Fußball").getParent().getValue());
        }
        assertNull(copy(GRUENES_HERZ, "Kostenstellen"));
        assertEquals(rootBommelId(BUEHNEFREI), single(copy(BUEHNEFREI, "Kostenstellen").getId()));

        given().get("/verbaende/" + LANDESVERBAND + "/category-groups")
                .then()
                .statusCode(200)
                .body("id", contains((int) id))
                .body("[0].inherited", is(false))
                .body("[0].extensionRule", is("CHILDREN_ONLY"))
                .body("[0].verband.slug", is(LANDESVERBAND))
                .body("[0].values.value", contains("Verwaltung", "Jugend", "Fußball"));
    }

    @Test
    @DisplayName("in the organization the group names the association and cannot be changed, only extended per rule")
    void copyIsLockedInTheOrganization() {
        create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        Map<String, CategoryGroupValue> values = values(copyId);
        String org = "/v/" + BUEHNEFREI + "/category-groups";

        given().get(org)
                .then()
                .statusCode(200)
                .body("find { it.name == 'Kostenstellen' }.presetSource", is("VERBAND"))
                .body("find { it.name == 'Kostenstellen' }.presetVerbandName", is("Landesverband Test"));

        // even the association's managers, who act as owners there, change the copy only through the association
        given().contentType(JSON)
                .body("{\"name\":\"Anders\",\"required\":false,\"bommelIds\":[" + rootBommelId(BUEHNEFREI) + "]}")
                .put(org + "/" + copyId)
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        given().delete(org + "/" + copyId).then().statusCode(409).body("code", is("PRESET_LOCKED"));
        given().delete(org + "/" + copyId + "/values/" + values.get("Fußball").getId())
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        given().contentType(JSON)
                .body("{\"values\":[\"Eigenes\"]}")
                .post(org + "/" + copyId + "/values")
                .then()
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        given().contentType(JSON)
                .body("{\"values\":[\"Handball\"],\"parentId\":" + values.get("Jugend").getId() + "}")
                .post(org + "/" + copyId + "/values")
                .then()
                .statusCode(200);
        given().contentType(JSON)
                .body("{\"parentId\":null,\"bookable\":true,\"hidden\":true}")
                .put(org + "/" + copyId + "/values/" + values.get("Verwaltung").getId())
                .then()
                .statusCode(200);
        assertTrue(values(copyId).get("Verwaltung").isHidden());
    }

    // --- sync -----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a new value takes over an own value of the same text, moves it under its parent, bookings stay")
    void newValueTakesOverOwnValue() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        long ownId = addOwn(BUEHNEFREI, copyId, "Sommerfest", values(copyId).get("Jugend").getId());
        book(1L, copyId, "Sommerfest");

        long verwaltung = templateValueId(id, "Verwaltung");
        given().contentType(JSON)
                .body("{\"values\":[\"Sommerfest\"],\"parentId\":" + verwaltung + "}")
                .post(groups(LANDESVERBAND) + "/" + id + "/values")
                .then()
                .statusCode(200);

        CategoryGroupValue taken = values(copyId).get("Sommerfest");
        assertEquals(ownId, taken.getId());
        assertTrue(taken.isPreset());
        assertEquals("Verwaltung", taken.getParent().getValue());
        assertEquals("Sommerfest", booked(1L, copyId));
        assertTrue(values(copy(KAELTEKRIEGER, "Kostenstellen").getId()).containsKey("Sommerfest"));
    }

    @Test
    @DisplayName("a moved value moves everywhere, and own children of a value that gets a parent come along")
    void movedValueMovesEverywhere() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        addOwn(BUEHNEFREI, copyId, "Büro", values(copyId).get("Verwaltung").getId());

        given().contentType(JSON)
                .body("{\"parentId\":null,\"bookable\":false}")
                .put(groups(LANDESVERBAND) + "/" + id + "/values/" + templateValueId(id, "Fußball"))
                .then()
                .statusCode(200);
        given().contentType(JSON)
                .body("{\"parentId\":" + templateValueId(id, "Jugend") + ",\"bookable\":true}")
                .put(groups(LANDESVERBAND) + "/" + id + "/values/" + templateValueId(id, "Verwaltung"))
                .then()
                .statusCode(200);

        Map<String, CategoryGroupValue> values = values(copyId);
        assertNull(values.get("Fußball").getParent());
        assertFalse(values.get("Fußball").isBookable());
        assertEquals("Jugend", values.get("Verwaltung").getParent().getValue());
        assertEquals("Jugend", values.get("Büro").getParent().getValue());
        assertNull(values(copy(KAELTEKRIEGER, "Kostenstellen").getId()).get("Fußball").getParent());
    }

    @Test
    @DisplayName("a withdrawn value becomes an own, hidden value, bookings keep it, later organizations never get it")
    void withdrawnValueBecomesOwnAndHidden() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        book(1L, copyId, "Fußball");

        given().delete(groups(LANDESVERBAND) + "/" + id + "/values/" + templateValueId(id, "Fußball"))
                .then()
                .statusCode(204);

        CategoryGroupValue fussball = values(copyId).get("Fußball");
        assertFalse(fussball.isPreset());
        assertNull(fussball.getSourceValueId());
        assertTrue(fussball.isHidden());
        assertEquals("Fußball", booked(1L, copyId));
        assertTrue(QuarkusTransaction.requiringNew()
                .call(() -> VerbandCategoryValue.<VerbandCategoryValue> find("value", "Fußball")
                        .firstResult()
                        .isWithdrawn()));
        given().get(groups(LANDESVERBAND)).then().body("[0].values.value", not(hasItem("Fußball")));

        given().contentType(JSON)
                .body("{\"name\":\"KG Nord e.V.\",\"slug\":\"kg-nord\",\"type\":\"EINGETRAGENER_VEREIN\",\"country\":\"DE\"}")
                .post("/verbaende/" + LANDESVERBAND + "/vereine")
                .then()
                .statusCode(201);
        assertEquals(Map.of("Verwaltung", true, "Jugend", true).keySet(),
                values(copy("kg-nord", "Kostenstellen").getId()).keySet());
    }

    @Test
    @DisplayName("a stricter rule keeps the own values that are there, but allows no new ones")
    void stricterRuleKeepsOwnValues() {
        long id = create(LANDESVERBAND, """
                {"name":"Projekte","extensionRule":"FREE","values":[{"value":"Sommerfest"}]}
                """);
        long copyId = copy(BUEHNEFREI, "Projekte").getId();
        addOwn(BUEHNEFREI, copyId, "Eigenes", null);

        given().contentType(JSON)
                .body("{\"name\":\"Projekte\",\"required\":false,\"extensionRule\":\"CHILDREN_ONLY\"}")
                .put(groups(LANDESVERBAND) + "/" + id)
                .then()
                .statusCode(200)
                .body("extensionRule", is("CHILDREN_ONLY"));

        assertEquals(ExtensionRule.CHILDREN_ONLY, copy(BUEHNEFREI, "Projekte").getExtensionRule());
        assertTrue(values(copyId).containsKey("Eigenes"));
        given().contentType(JSON)
                .body("{\"values\":[\"Noch eins\"]}")
                .post("/v/" + BUEHNEFREI + "/category-groups/" + copyId + "/values")
                .then()
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("making a preset mandatory shows the confirmed bookings it affects and needs a confirmation")
    void mandatoryNeedsConfirmation() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        book(1L, copyId, "Verwaltung");
        long confirmed = confirmedWithBommel(BUEHNEFREI);
        assertTrue(confirmed > 1);

        given().contentType(JSON)
                .body("{\"required\":true}")
                .post(groups(LANDESVERBAND) + "/" + id + "/impact")
                .then()
                .statusCode(200)
                .body("affectedCount", is((int) confirmed - 1))
                .body("organizationCount", is(1));

        given().contentType(JSON)
                .body("{\"name\":\"Kostenstellen\",\"required\":true,\"extensionRule\":\"CHILDREN_ONLY\"}")
                .put(groups(LANDESVERBAND) + "/" + id)
                .then()
                .statusCode(409)
                .body("code", is("REOPEN_CONFIRMATION_REQUIRED"))
                .body("affectedCount", is((int) confirmed - 1));
        assertFalse(copy(BUEHNEFREI, "Kostenstellen").isRequired());
        assertEquals(confirmed, confirmedWithBommel(BUEHNEFREI));

        given().contentType(JSON)
                .body("{\"name\":\"Kostenstellen\",\"required\":true,\"extensionRule\":\"CHILDREN_ONLY\",\"confirmReopen\":true}")
                .put(groups(LANDESVERBAND) + "/" + id)
                .then()
                .statusCode(200)
                .body("required", is(true));
        assertTrue(copy(BUEHNEFREI, "Kostenstellen").isRequired());
        assertTrue(copy(KAELTEKRIEGER, "Kostenstellen").isRequired());
        assertEquals(1, confirmedWithBommel(BUEHNEFREI));
    }

    @Test
    @DisplayName("withdrawing a group turns the copies into own groups with own values, bookings stay")
    void withdrawnGroupBecomesOwn() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        book(1L, copyId, "Jugend");

        given().delete(groups(LANDESVERBAND) + "/" + id).then().statusCode(204);

        CategoryGroup own = copy(BUEHNEFREI, "Kostenstellen");
        assertEquals(copyId, own.getId());
        assertFalse(own.isPreset());
        assertNull(own.getPresetSource());
        assertEquals(ExtensionRule.FREE, own.getExtensionRule());
        assertTrue(values(copyId).values()
                .stream()
                .noneMatch(v -> v.isPreset() || v.isHidden() || v.getSourceValueId() != null));
        assertEquals("Jugend", booked(1L, copyId));
        given().get(groups(LANDESVERBAND)).then().statusCode(200).body("$", org.hamcrest.Matchers.empty());
    }

    // --- nested associations --------------------------------------------------------------------------------------

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("a sub-association extends a preset from above within its rule and may only make the rule stricter")
    void subAssociationExtendsWithinTheRule() {
        long id = createKostenstellenAsMara(LANDESVERBAND);
        appoint(BEZIRK, "annekathrinfeldhoff@inter-mail.none");
        String bezirk = groups(BEZIRK) + "/" + id;

        given().get(groups(BEZIRK))
                .then()
                .statusCode(200)
                .body("[0].inherited", is(true))
                .body("[0].verband.slug", is(LANDESVERBAND))
                .body("[0].inheritedExtensionRule", is("CHILDREN_ONLY"))
                .body("[0].values.inherited", org.hamcrest.Matchers.everyItem(is(true)));
        given().get(groups(LANDESVERBAND)).then().statusCode(404);

        given().contentType(JSON)
                .body("{\"values\":[\"Eigene Oberkategorie\"]}")
                .post(bezirk + "/values")
                .then()
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + templateValueId(id, "Jugend") + "}")
                .post(bezirk + "/values")
                .then()
                .statusCode(200)
                .body("values.find { it.value == 'Eishockey' }.inherited", is(false));

        assertTrue(values(copy(KAELTEKRIEGER, "Kostenstellen").getId()).get("Eishockey").isPreset());
        assertFalse(values(copy(BUEHNEFREI, "Kostenstellen").getId()).containsKey("Eishockey"));

        // what comes from above is locked
        given().delete(bezirk + "/values/" + templateValueId(id, "Jugend"))
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        given().delete(bezirk).then().statusCode(409).body("code", is("PRESET_LOCKED"));
        given().contentType(JSON)
                .body("{\"name\":\"Anders\",\"required\":false,\"extensionRule\":\"CHILDREN_ONLY\"}")
                .put(bezirk)
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));

        // the rule only gets stricter downwards
        given().contentType(JSON)
                .body("{\"name\":\"Kostenstellen\",\"required\":false,\"extensionRule\":\"FREE\"}")
                .put(bezirk)
                .then()
                .statusCode(400);
        given().contentType(JSON)
                .body("{\"name\":\"Kostenstellen\",\"required\":false,\"extensionRule\":\"NONE\"}")
                .put(bezirk)
                .then()
                .statusCode(200)
                .body("extensionRule", is("NONE"));
        assertEquals(ExtensionRule.NONE, copy(KAELTEKRIEGER, "Kostenstellen").getExtensionRule());
        assertEquals(ExtensionRule.CHILDREN_ONLY, copy(BUEHNEFREI, "Kostenstellen").getExtensionRule());
    }

    @Test
    @DisplayName("a value the association adds that a sub-association has already becomes the association's")
    void associationTakesOverAValueFromBelow() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long jugend = templateValueId(id, "Jugend");
        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + jugend + "}")
                .post(groups(BEZIRK) + "/" + id + "/values")
                .then()
                .statusCode(200);
        long kaelteCopy = copy(KAELTEKRIEGER, "Kostenstellen").getId();
        long before = values(kaelteCopy).get("Eishockey").getId();

        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + jugend + "}")
                .post(groups(LANDESVERBAND) + "/" + id + "/values")
                .then()
                .statusCode(200)
                .body("values.find { it.value == 'Eishockey' }.inherited", is(false));

        assertEquals(before, values(kaelteCopy).get("Eishockey").getId());
        assertTrue(values(copy(BUEHNEFREI, "Kostenstellen").getId()).get("Eishockey").isPreset());
    }

    @Test
    @DisplayName("moving an association brings its organizations the presets of its new place, and lets go the old")
    void movingAnAssociationResyncs() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + templateValueId(id, "Jugend") + "}")
                .post(groups(BEZIRK) + "/" + id + "/values")
                .then()
                .statusCode(200);
        long oberverband = createOberverband();
        create(OBERVERBAND, "{\"name\":\"Turniere\",\"values\":[{\"value\":\"Pokal\"}]}");
        clearInvocations(verbandRepository);

        verbandAdminService.update(BEZIRK, new AdminVerbandUpdateInput("Bezirk Test", OBERVERBAND));

        // old place, new place and what is below, in one go
        verify(verbandRepository).lockAll(argThat(
                (Collection<Long> ids) -> ids.containsAll(Set.of(landesverbandId, bezirkId, oberverband))));
        CategoryGroup released = copy(KAELTEKRIEGER, "Kostenstellen");
        assertFalse(released.isPreset());
        assertTrue(values(released.getId()).values()
                .stream()
                .noneMatch(v -> v.isPreset() || v.getSourceValueId() != null));
        assertTrue(copy(KAELTEKRIEGER, "Turniere").isPreset());
        assertTrue(values(copy(KAELTEKRIEGER, "Turniere").getId()).get("Pokal").isPreset());

        // what the sub-association added above is withdrawn there, so the text is free again
        assertTrue(QuarkusTransaction.requiringNew()
                .call(() -> VerbandCategoryValue.<VerbandCategoryValue> find("value", "Eishockey")
                        .firstResult()
                        .isWithdrawn()));
        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"]}")
                .post(groups(LANDESVERBAND) + "/" + id + "/values")
                .then()
                .statusCode(200);
        assertTrue(values(copy(BUEHNEFREI, "Kostenstellen").getId()).get("Eishockey").isPreset());
    }

    @Test
    @DisplayName("moving an association drops the stricter rules it set on presets of its old place")
    void movingAnAssociationDropsItsStricterRules() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        given().contentType(JSON)
                .body("{\"name\":\"Kostenstellen\",\"required\":false,\"extensionRule\":\"NONE\"}")
                .put(groups(BEZIRK) + "/" + id)
                .then()
                .statusCode(200);
        assertEquals(ExtensionRule.NONE, copy(KAELTEKRIEGER, "Kostenstellen").getExtensionRule());
        createOberverband();

        verbandAdminService.update(BEZIRK, new AdminVerbandUpdateInput("Bezirk Test", OBERVERBAND));

        assertEquals(0L, ruleOverrides(id));
        // back below the association: the preset's own rule applies again, not the one set before the move
        verbandAdminService.update(BEZIRK, new AdminVerbandUpdateInput("Bezirk Test", LANDESVERBAND));
        CategoryGroup copy = copy(KAELTEKRIEGER, "Kostenstellen");
        assertTrue(copy.isPreset());
        assertEquals(ExtensionRule.CHILDREN_ONLY, copy.getExtensionRule());
    }

    @Test
    @DisplayName("moving an association to a sibling withdraws what it added under a category of its old parent")
    void movingAnAssociationWithdrawsSubcategoriesUnderALostParent() {
        // L ← B ← Ortsverband (kaeltekrieger); L ← Bezirk Süd
        createVerband("Ortsverband Test", ORTSVERBAND, BEZIRK);
        createVerband("Bezirk Süd", BEZIRK_SUED, LANDESVERBAND);
        moveOrganization(KAELTEKRIEGER, ORTSVERBAND);
        long id = create(LANDESVERBAND,
                "{\"name\":\"Kostenstellen\",\"extensionRule\":\"FREE\",\"values\":[{\"value\":\"Verwaltung\"}]}");
        given().contentType(JSON)
                .body("{\"values\":[\"Bezirksprojekte\"]}")
                .post(groups(BEZIRK) + "/" + id + "/values")
                .then()
                .statusCode(200);
        given().contentType(JSON)
                .body("{\"values\":[\"Sommerfest\"],\"parentId\":" + templateValueId(id, "Bezirksprojekte") + "}")
                .post(groups(ORTSVERBAND) + "/" + id + "/values")
                .then()
                .statusCode(200);
        long copyId = copy(KAELTEKRIEGER, "Kostenstellen").getId();
        assertTrue(values(copyId).get("Sommerfest").isPreset());

        verbandAdminService.update(ORTSVERBAND, new AdminVerbandUpdateInput("Ortsverband Test", BEZIRK_SUED));

        // the parent no longer applies: the subcategory goes with it instead of becoming a preset top-level category
        assertTrue(QuarkusTransaction.requiringNew()
                .call(() -> VerbandCategoryValue.<VerbandCategoryValue> find("value", "Sommerfest")
                        .firstResult()
                        .isWithdrawn()));
        Map<String, CategoryGroupValue> values = values(copyId);
        assertEquals(Set.of("Verwaltung"), values.values()
                .stream()
                .filter(CategoryGroupValue::isPreset)
                .map(CategoryGroupValue::getValue)
                .collect(java.util.stream.Collectors.toSet()));
        CategoryGroupValue sommerfest = values.get("Sommerfest");
        assertFalse(sommerfest.isPreset());
        assertEquals("Bezirksprojekte", sommerfest.getParent().getValue());
    }

    @Test
    @DisplayName("a sync leaves out a subcategory whose parent does not apply to the organization")
    void syncSkipsSubcategoryUnderAParentThatDoesNotApply() {
        createVerband("Bezirk Süd", BEZIRK_SUED, LANDESVERBAND);
        long id = create(LANDESVERBAND,
                "{\"name\":\"Kostenstellen\",\"extensionRule\":\"FREE\",\"values\":[{\"value\":\"Verwaltung\"}]}");
        given().contentType(JSON)
                .body("{\"values\":[\"Südprojekte\"]}")
                .post(groups(BEZIRK_SUED) + "/" + id + "/values")
                .then()
                .statusCode(200);
        // data the service never writes itself: a value of B (above kaeltekrieger) under a value of its sibling
        QuarkusTransaction.requiringNew().run(() -> {
            VerbandCategoryValue parent = VerbandCategoryValue.<VerbandCategoryValue> find("value", "Südprojekte")
                    .firstResult();
            VerbandCategoryValue orphan = new VerbandCategoryValue(parent.getGroup(),
                    verbandRepository.findBySlug(BEZIRK), "Verwaiste", 99);
            orphan.setParent(parent);
            orphan.persist();
        });

        given().contentType(JSON)
                .body("{\"values\":[\"Neu\"]}")
                .post(groups(LANDESVERBAND) + "/" + id + "/values")
                .then()
                .statusCode(200);

        Map<String, CategoryGroupValue> values = values(copy(KAELTEKRIEGER, "Kostenstellen").getId());
        assertTrue(values.get("Neu").isPreset());
        assertFalse(values.containsKey("Verwaiste"));
    }

    @Test
    @DisplayName("a move that would bring two presets of the same name together is refused, and nothing changes")
    void moveRefusedWhenPresetNamesClash() {
        createOberverband();
        create(OBERVERBAND, "{\"name\":\"Turniere\",\"values\":[{\"value\":\"Pokal\"}]}");
        create(BEZIRK, "{\"name\":\"turniere\",\"values\":[{\"value\":\"Liga\"}]}");

        PresetConflictException refused = org.junit.jupiter.api.Assertions.assertThrows(
                PresetConflictException.class,
                () -> verbandAdminService.update(BEZIRK, new AdminVerbandUpdateInput("Bezirk Test", OBERVERBAND)));

        assertEquals(409, refused.getResponse().getStatus());
        assertEquals(PresetConflictException.NAME_TAKEN,
                ((Map<?, ?>) refused.getResponse().getEntity()).get("code"));
        assertEquals(landesverbandId, QuarkusTransaction.requiringNew()
                .call(() -> verbandRepository.findBySlug(BEZIRK).getParent().getId()));
        assertNull(copy(KAELTEKRIEGER, "Turniere"));
    }

    @Test
    @DisplayName("a top-level category with subcategories from below cannot get a parent: 409 with a code")
    void topLevelWithSubcategoriesFromBelowCannotMove() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long verwaltung = templateValueId(id, "Verwaltung");
        long jugend = templateValueId(id, "Jugend");
        given().contentType(JSON)
                .body("{\"values\":[\"Kasse\"],\"parentId\":" + verwaltung + "}")
                .post(groups(BEZIRK) + "/" + id + "/values")
                .then()
                .statusCode(200);

        given().contentType(JSON)
                .body("{\"parentId\":" + jugend + ",\"bookable\":true}")
                .put(groups(LANDESVERBAND) + "/" + id + "/values/" + verwaltung)
                .then()
                .statusCode(409)
                .body("code", is(PresetConflictException.SUBCATEGORIES_BELOW));
        // own subcategories the association sees itself: still a plain 400
        given().contentType(JSON)
                .body("{\"parentId\":" + verwaltung + ",\"bookable\":true}")
                .put(groups(LANDESVERBAND) + "/" + id + "/values/" + jugend)
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("a category text a sibling association holds is refused without claiming it is below")
    void valueTakenBySiblingSaysNothingAboutBelow() {
        createVerband("Bezirk Süd", BEZIRK_SUED, LANDESVERBAND);
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long jugend = templateValueId(id, "Jugend");
        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + jugend + "}")
                .post(groups(BEZIRK_SUED) + "/" + id + "/values")
                .then()
                .statusCode(200);

        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + jugend + "}")
                .post(groups(BEZIRK) + "/" + id + "/values")
                .then()
                .statusCode(409)
                .body("code", is(PresetConflictException.VALUE_TAKEN))
                .body("message", not(org.hamcrest.Matchers.containsString("below")));
    }

    @Test
    @DisplayName("a withdrawn value that comes back is preset again and shown again in the organizations")
    void withdrawnValueComesBack() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        long before = values(copyId).get("Fußball").getId();
        given().delete(groups(LANDESVERBAND) + "/" + id + "/values/" + templateValueId(id, "Fußball"))
                .then()
                .statusCode(204);
        assertTrue(values(copyId).get("Fußball").isHidden());

        given().contentType(JSON)
                .body("{\"values\":[\"Fußball\"],\"parentId\":" + templateValueId(id, "Jugend") + "}")
                .post(groups(LANDESVERBAND) + "/" + id + "/values")
                .then()
                .statusCode(200)
                .body("values.value", hasItem("Fußball"));

        CategoryGroupValue back = values(copyId).get("Fußball");
        assertEquals(before, back.getId());
        assertTrue(back.isPreset());
        assertNotNull(back.getSourceValueId());
        assertFalse(back.isHidden());
        assertEquals("Jugend", back.getParent().getValue());
    }

    // --- organizations joining and leaving ------------------------------------------------------------------------

    @Test
    @DisplayName("an organization created in a sub-association gets the presets of every association above")
    void createdOrganizationGetsAllPresets() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        given().contentType(JSON)
                .body("{\"values\":[\"Eishockey\"],\"parentId\":" + templateValueId(id, "Jugend") + "}")
                .post(groups(BEZIRK) + "/" + id + "/values")
                .then()
                .statusCode(200);
        create(BEZIRK, "{\"name\":\"Turniere\",\"values\":[{\"value\":\"Pokal\"}]}");

        given().contentType(JSON)
                .body("{\"name\":\"KG Süd e.V.\",\"slug\":\"kg-sued\",\"type\":\"EINGETRAGENER_VEREIN\",\"country\":\"DE\"}")
                .post("/verbaende/" + BEZIRK + "/vereine")
                .then()
                .statusCode(201);

        assertEquals(4, values(copy("kg-sued", "Kostenstellen").getId()).size());
        assertTrue(copy("kg-sued", "Turniere").isPreset());
        assertNull(copy(BUEHNEFREI, "Turniere"));
    }

    @Test
    @DisplayName("attaching an organization adopts the presets; an own group of the same name in any case gets \"(alt)\"")
    void attachingAdoptsPresets() {
        create(LANDESVERBAND, KOSTENSTELLEN);
        QuarkusTransaction.requiringNew().run(() -> {
            Organization gruenesHerz = organizationRepository.findBySlug(GRUENES_HERZ);
            CategoryGroup own = new CategoryGroup();
            own.setName("kostenstellen");
            own.setOrganization(gruenesHerz);
            categoryGroupRepository.persist(own);
        });

        verbandAdminService.attach(LANDESVERBAND, organizationId(GRUENES_HERZ));

        assertTrue(copy(GRUENES_HERZ, "Kostenstellen").isPreset());
        CategoryGroup old = copy(GRUENES_HERZ, "kostenstellen (alt)");
        assertNotNull(old);
        assertFalse(old.isPreset());
    }

    @Test
    @DisplayName("detaching an organization turns its association groups into own groups, bookings stay")
    void detachingReleasesPresets() {
        create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        book(1L, copyId, "Fußball");
        long bob = QuarkusTransaction.requiringNew().call(() -> memberRepository.findByEmail(BOB_EMAIL).id);
        clearInvocations(verbandRepository);

        verbandAdminService.detach(LANDESVERBAND, organizationId(BUEHNEFREI), bob);

        // the associations it leaves are locked, so no sync of theirs adds to it meanwhile
        verify(verbandRepository).lockAll(argThat((Collection<Long> ids) -> ids.contains(landesverbandId)));
        assertEquals(0L, (long) QuarkusTransaction.requiringNew()
                .call(() -> categoryGroupRepository.count("organization.slug = ?1 and presetSource = ?2", BUEHNEFREI,
                        PresetSource.VERBAND)));
        assertEquals(0L, (long) QuarkusTransaction.requiringNew()
                .call(() -> categoryGroupValueRepository.count(
                        "categoryGroup.organization.slug = ?1 and sourceValueId is not null", BUEHNEFREI)));

        CategoryGroup own = copy(BUEHNEFREI, "Kostenstellen");
        assertFalse(own.isPreset());
        assertEquals(ExtensionRule.FREE, own.getExtensionRule());
        assertTrue(values(copyId).values().stream().noneMatch(v -> v.isPreset() || v.isHidden()));
        assertEquals("Fußball", booked(1L, copyId));
    }

    // --- locking --------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("association locks do not wait for the key share that inserting a row referencing one takes")
    void associationLocksLeaveKeyShareAlone() throws Exception {
        CountDownLatch shared = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> keyShare = executor.submit(() -> QuarkusTransaction.requiringNew().run(() -> {
                entityManager.createNativeQuery("select id from verband where id = :id for key share")
                        .setParameter("id", landesverbandId)
                        .getResultList();
                shared.countDown();
                await(done);
            }));
            await(shared);
            QuarkusTransaction.requiringNew().run(() -> {
                entityManager.createNativeQuery("set local lock_timeout = '3s'").executeUpdate();
                verbandRepository.lockAll(List.of(landesverbandId, bezirkId));
            });
            done.countDown();
            keyShare.get(10, TimeUnit.SECONDS);
        } finally {
            done.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("an organization created below waits for a preset change above instead of deadlocking with it")
    void organizationCreationWaitsForAPresetChange() throws Exception {
        Member mara = QuarkusTransaction.requiringNew().call(() -> memberRepository.findByEmail(MARA_EMAIL));
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch goOn = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // a preset change of the sub-association: holds the association above, later needs its own
            Future<?> presetChange = executor.submit(() -> QuarkusTransaction.requiringNew().run(() -> {
                entityManager.createNativeQuery("set local lock_timeout = '5s'").executeUpdate();
                verbandRepository.lockAll(List.of(landesverbandId));
                locked.countDown();
                await(goOn);
                verbandRepository.lockAll(List.of(bezirkId));
            }));
            await(locked);
            Future<?> creation = executor.submit(() -> verbandService.createOrganization(mara, BEZIRK,
                    new OrganizationInput("KG Ost e.V.", "kg-ost", OrganizationType.EINGETRAGENER_VEREIN, null, null,
                            null, null, null, null, "DE", null, null, null, null, null)));
            awaitLockWait();
            goOn.countDown();

            presetChange.get(20, TimeUnit.SECONDS);
            creation.get(20, TimeUnit.SECONDS);
        } finally {
            goOn.countDown();
            executor.shutdownNow();
        }
        assertNotNull(QuarkusTransaction.requiringNew().call(() -> organizationRepository.findBySlug("kg-ost")));
    }

    // --- access ---------------------------------------------------------------------------------------------------

    @Test
    @TestSecurity(user = ANNEKATHRIN_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = ANNEKATHRIN_SUB))
    @DisplayName("answers 404 to anyone who does not manage the association")
    void outsidersGetNotFound() {
        long id = createKostenstellenAsMara(LANDESVERBAND);
        String base = groups(LANDESVERBAND);

        given().get(base).then().statusCode(404);
        given().contentType(JSON).body(KOSTENSTELLEN).post(base).then().statusCode(404);
        given().contentType(JSON)
                .body("{\"name\":\"X\",\"required\":true,\"extensionRule\":\"FREE\"}")
                .put(base + "/" + id)
                .then()
                .statusCode(404);
        given().contentType(JSON).body("{\"values\":[\"X\"]}").post(base + "/" + id + "/values").then().statusCode(404);
        given().contentType(JSON)
                .body("{\"parentId\":null,\"bookable\":false}")
                .put(base + "/" + id + "/values/" + templateValueId(id, "Jugend"))
                .then()
                .statusCode(404);
        given().delete(base + "/" + id + "/values/" + templateValueId(id, "Jugend")).then().statusCode(404);
        given().contentType(JSON).body("{\"required\":true}").post(base + "/" + id + "/impact").then().statusCode(404);
        given().delete(base + "/" + id).then().statusCode(404);
        assertNotNull(copy(BUEHNEFREI, "Kostenstellen"));
        assertTrue(copy(BUEHNEFREI, "Kostenstellen").isPreset());
    }

    @Test
    @TestSecurity(user = BOB_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB_SUB))
    @DisplayName("an admin of an organization below gets 404 from the association's presets, too")
    void organizationAdminGetsNotFound() {
        long id = createKostenstellenAsMara(LANDESVERBAND);
        String base = groups(LANDESVERBAND);
        long jugend = templateValueId(id, "Jugend");

        given().get(base).then().statusCode(404);
        given().contentType(JSON).body(KOSTENSTELLEN).post(base).then().statusCode(404);
        given().contentType(JSON)
                .body("{\"name\":\"X\",\"required\":true,\"extensionRule\":\"FREE\"}")
                .put(base + "/" + id)
                .then()
                .statusCode(404);
        given().contentType(JSON).body("{\"values\":[\"X\"]}").post(base + "/" + id + "/values").then().statusCode(404);
        given().contentType(JSON)
                .body("{\"parentId\":null,\"bookable\":false}")
                .put(base + "/" + id + "/values/" + jugend)
                .then()
                .statusCode(404);
        given().delete(base + "/" + id + "/values/" + jugend).then().statusCode(404);
        given().contentType(JSON).body("{\"required\":true}").post(base + "/" + id + "/impact").then().statusCode(404);
        given().delete(base + "/" + id).then().statusCode(404);
        assertTrue(values(copy(BUEHNEFREI, "Kostenstellen").getId()).get("Jugend").isBookable());
    }

    @Test
    @DisplayName("a group of another association answers 404")
    void groupOfAnotherAssociationIsNotFound() {
        long id = create(BEZIRK, "{\"name\":\"Turniere\",\"values\":[{\"value\":\"Pokal\"}]}");
        given().delete(groups(LANDESVERBAND) + "/" + id).then().statusCode(404);
        given().get(groups(LANDESVERBAND)).then().statusCode(200).body("name", not(hasItem("Turniere")));
        given().get(groups(BEZIRK))
                .then()
                .statusCode(200)
                .body("name", containsInAnyOrder("Turniere"))
                .body("[0].inheritedExtensionRule", nullValue());
    }

    @Test
    @DisplayName("a preset in the test data reaches the organizations below as it would through the association")
    void testdataPresetIsSyncedBelow() {
        TestdataConfig.VerbandCategoryGroupData preset = new TestdataConfig.VerbandCategoryGroupData();
        preset.setVerbandId(landesverbandId);
        preset.setName("Kostenstellen");
        preset.setExtensionRule("CHILDREN_ONLY");
        preset.setValues(List.of("Projekte", "Verwaltung"));
        TestdataConfig config = new TestdataConfig();
        config.setVerbandCategoryGroups(List.of(preset));

        QuarkusTransaction.requiringNew().run(() -> verbandPresetDataLoader.loadData(config, entityManager));

        for (String slug : List.of(KAELTEKRIEGER, BUEHNEFREI)) {
            CategoryGroup copy = copy(slug, "Kostenstellen");
            assertNotNull(copy, slug);
            assertEquals(PresetSource.VERBAND, copy.getPresetSource());
            assertEquals(ExtensionRule.CHILDREN_ONLY, copy.getExtensionRule());
            assertFalse(copy.isRequired());
            Map<String, CategoryGroupValue> values = values(copy.getId());
            assertEquals(Set.of("Projekte", "Verwaltung"), values.keySet());
            assertTrue(values.values().stream().allMatch(v -> v.isPreset() && v.getSourceValueId() != null));
        }
        assertNull(copy(GRUENES_HERZ, "Kostenstellen"));
    }

    // --- helpers --------------------------------------------------------------------------------------------------

    /** A further association below the one with the parent's slug; Mara manages it through the one above. */
    private void createVerband(String name, String slug, String parentSlug) {
        QuarkusTransaction.requiringNew()
                .run(() -> verbandRepository
                        .persist(new Verband(name, slug, verbandRepository.findBySlug(parentSlug))));
    }

    /** Puts the organization below another association, without anything else (the test sets up the tree). */
    private void moveOrganization(String slug, String verbandSlug) {
        QuarkusTransaction.requiringNew()
                .run(() -> organizationRepository.findBySlug(slug)
                        .setVerband(verbandRepository.findBySlug(verbandSlug)));
    }

    /** A further top-level association "oberverband-test", managed by Mara too. */
    private long createOberverband() {
        return QuarkusTransaction.requiringNew().call(() -> {
            Verband other = new Verband("Oberverband Test", OBERVERBAND, null);
            verbandRepository.persist(other);
            verbandManagerRepository.persist(new VerbandManager(other, memberRepository.findByEmail(MARA_EMAIL)));
            return other.getId();
        });
    }

    private long ruleOverrides(long groupId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> ((Number) entityManager
                        .createNativeQuery("select count(*) from verband_category_group_rule where group_id = :id")
                        .setParameter("id", groupId)
                        .getSingleResult()).longValue());
    }

    /** Waits until some transaction waits for a lock, as the organization being created does for the association. */
    private void awaitLockWait() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            long waiting = QuarkusTransaction.requiringNew()
                    .call(() -> ((Number) entityManager
                            .createNativeQuery("select count(*) from pg_stat_activity"
                                    + " where wait_event_type = 'Lock' and datname = current_database()")
                            .getSingleResult()).longValue());
            if (waiting > 0) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Nobody waits for a lock");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    // --- import ---------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("importing an export file creates a preset with its hierarchy and copies it below")
    void importCreatesPreset() {
        String file = """
                {"formatVersion":1,"sourceKey":"fremd-123","name":" Sportarten ","required":false,"values":[
                  {"value":"Ballsport","bookable":false},{"value":"Fußball","parent":"Ballsport"},
                  {"value":"Schwimmen","hidden":true}]}
                """;
        given().contentType(JSON)
                .body("{\"file\":" + file + ",\"extensionRule\":\"CHILDREN_ONLY\"}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(200)
                .body("created", is(true))
                .body("addedValues", is(3))
                .body("group.name", is("Sportarten"))
                .body("group.extensionRule", is("CHILDREN_ONLY"))
                .body("group.sourceKey", not("fremd-123"))
                .body("group.values.value", contains("Ballsport", "Fußball", "Schwimmen"));

        for (String slug : List.of(KAELTEKRIEGER, BUEHNEFREI)) {
            CategoryGroup copy = copy(slug, "Sportarten");
            assertNotNull(copy, slug);
            assertEquals(PresetSource.VERBAND, copy.getPresetSource());
            Map<String, CategoryGroupValue> values = values(copy.getId());
            assertEquals("Ballsport", values.get("Fußball").getParent().getValue());
            assertFalse(values.get("Ballsport").isBookable());
            assertFalse(values.get("Schwimmen").isHidden());
        }
    }

    @Test
    @DisplayName("a file exported from an organization's copy extends the preset with the missing categories only")
    void importExtendsPresetFromSameSource() {
        long id = create(LANDESVERBAND, KOSTENSTELLEN);
        long copyId = copy(BUEHNEFREI, "Kostenstellen").getId();
        String file = given().get("/v/" + BUEHNEFREI + "/category-groups/" + copyId + "/export")
                .then()
                .statusCode(200)
                .extract()
                .asString();
        String extended = file.replace("\"values\":[",
                "\"values\":[{\"value\":\"Neu\"},{\"value\":\"Handball\",\"parent\":\"Jugend\",\"bookable\":false},");

        given().contentType(JSON)
                .body("{\"file\":" + extended + ",\"extensionRule\":\"NONE\"}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(200)
                .body("created", is(false))
                .body("addedValues", is(2))
                .body("group.id", is((int) id))
                .body("group.extensionRule", is("CHILDREN_ONLY"))
                .body("group.values.value", containsInAnyOrder("Verwaltung", "Jugend", "Fußball", "Neu", "Handball"));

        Map<String, CategoryGroupValue> values = values(copyId);
        assertEquals("Jugend", values.get("Handball").getParent().getValue());
        assertFalse(values.get("Handball").isBookable());
        assertTrue(values.get("Neu").isPreset());
        assertTrue(values(copy(KAELTEKRIEGER, "Kostenstellen").getId()).containsKey("Neu"));
    }

    @Test
    @DisplayName("importing a mandatory group needs the confirmation like creating one")
    void importOfMandatoryGroupNeedsConfirmation() {
        long confirmed = confirmedWithBommel(BUEHNEFREI);
        assertTrue(confirmed > 0);
        String body = "{\"file\":{\"formatVersion\":1,\"name\":\"Pflicht\",\"required\":true,\"values\":[{\"value\":\"A\"}]}";

        given().contentType(JSON)
                .body(body + "}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(409)
                .body("code", is("REOPEN_CONFIRMATION_REQUIRED"));
        assertNull(copy(BUEHNEFREI, "Pflicht"));

        given().contentType(JSON)
                .body(body + ",\"confirmReopen\":true}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(200)
                .body("created", is(true));
        assertTrue(copy(BUEHNEFREI, "Pflicht").isRequired());
    }

    @Test
    @DisplayName("an import with an unknown format, or the name of an existing preset, is refused")
    void invalidImportIsRefused() {
        create(LANDESVERBAND, KOSTENSTELLEN);
        given().contentType(JSON)
                .body("{\"file\":{\"formatVersion\":99,\"name\":\"X\",\"values\":[]}}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(400);
        given().contentType(JSON)
                .body("{\"file\":{\"formatVersion\":1,\"name\":\"Kostenstellen\",\"values\":[]}}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(409)
                .body("code", is(PresetConflictException.NAME_TAKEN));
    }

    @Test
    @TestSecurity(user = BOB_EMAIL)
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB_SUB))
    @DisplayName("an organization admin cannot import into the association")
    void importByOrganizationAdminIsNotFound() {
        given().contentType(JSON)
                .body("{\"file\":{\"formatVersion\":1,\"name\":\"X\",\"values\":[]}}")
                .post(groups(LANDESVERBAND) + "/import")
                .then()
                .statusCode(404);
    }

    private static String groups(String slug) {
        return "/verbaende/" + slug + "/category-groups";
    }

    private long create(String slug, String body) {
        ExtractableResponse<Response> response = given().contentType(JSON)
                .body(body)
                .post(groups(slug))
                .then()
                .statusCode(201)
                .extract();
        return response.jsonPath().getLong("id");
    }

    /** Creates the preset "Kostenstellen" in the association as Mara, from a test that runs as somebody else. */
    private long createKostenstellenAsMara(String slug) {
        Member mara = QuarkusTransaction.requiringNew().call(() -> memberRepository.findByEmail(MARA_EMAIL));
        return verbandPresetService.create(mara, slug, new VerbandCategoryGroupCreateRequest("Kostenstellen", false,
                ExtensionRule.CHILDREN_ONLY,
                List.of(CategoryValueEntry.of("Verwaltung"), CategoryValueEntry.of("Jugend"),
                        new CategoryValueEntry("Fußball", "Jugend", null, null)),
                false)).id();
    }

    private long templateValueId(long groupId, String text) {
        return QuarkusTransaction.requiringNew()
                .call(() -> VerbandCategoryValue.<VerbandCategoryValue> find("group.id = ?1 and value = ?2", groupId,
                        text).firstResult().getId());
    }

    private CategoryGroup copy(String slug, String name) {
        return QuarkusTransaction.requiringNew()
                .call(() -> categoryGroupRepository.find("organization.slug = ?1 and name = ?2", slug, name)
                        .firstResult());
    }

    private Map<String, CategoryGroupValue> values(long groupId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Map<String, CategoryGroupValue> values = new HashMap<>();
            for (CategoryGroupValue value : categoryGroupValueRepository.list("categoryGroup.id", groupId)) {
                if (value.getParent() != null) {
                    value.getParent().getValue();
                }
                values.put(value.getValue(), value);
            }
            return values;
        });
    }

    private long single(long groupId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> categoryGroupRepository.findById(groupId).getBommels().iterator().next().id);
    }

    private long rootBommelId(String slug) {
        return QuarkusTransaction.requiringNew()
                .call(() -> organizationRepository.findBySlug(slug).getRootBommel().id);
    }

    private long organizationId(String slug) {
        return QuarkusTransaction.requiringNew().call(() -> organizationRepository.findBySlug(slug).getId());
    }

    /** Adds an own value to an organization's copy, as its admin Bob would (Mara acts as owner there, the same). */
    private long addOwn(String slug, long copyId, String text, Long parentId) {
        given().contentType(JSON)
                .body("{\"values\":[\"" + text + "\"],\"parentId\":" + parentId + "}")
                .post("/v/" + slug + "/category-groups/" + copyId + "/values")
                .then()
                .statusCode(200);
        CategoryGroupValue value = values(copyId).get(text);
        assertFalse(value.isPreset());
        return value.getId();
    }

    private void book(long transactionId, long groupId, String value) {
        QuarkusTransaction.requiringNew().run(() -> {
            Transaction transaction = transactionRepository.findById(transactionId);
            transaction.replaceCategoryValues(Map.of(groupId, value));
            transaction.setStatus(TransactionStatus.CONFIRMED);
        });
    }

    private String booked(long transactionId, long groupId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> transactionRepository.findById(transactionId)
                        .getCategoryValues()
                        .stream()
                        .filter(v -> v.getCategoryGroupId().equals(groupId))
                        .findFirst()
                        .map(v -> v.getValue())
                        .orElse(null));
    }

    private long confirmedWithBommel(String slug) {
        return QuarkusTransaction.requiringNew()
                .call(() -> transactionRepository.count(
                        "organization.slug = ?1 and status = ?2 and bommel is not null", slug,
                        TransactionStatus.CONFIRMED));
    }

    private void appoint(String slug, String email) {
        QuarkusTransaction.requiringNew().run(() -> {
            Verband verband = verbandRepository.findBySlug(slug);
            VerbandManager appointment = new VerbandManager(verband, memberRepository.findByEmail(email));
            verbandManagerRepository.persist(appointment);
        });
    }
}
