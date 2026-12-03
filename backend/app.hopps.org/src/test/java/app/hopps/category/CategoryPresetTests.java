package app.hopps.category;

import app.hopps.bommel.domain.Bommel;
import app.hopps.category.api.CategoryGroupResource;
import app.hopps.category.domain.CategoryGroup;
import app.hopps.category.domain.CategoryGroupValue;
import app.hopps.category.domain.ExtensionRule;
import app.hopps.category.domain.PresetSource;
import app.hopps.category.repository.CategoryGroupRepository;
import app.hopps.category.repository.CategoryGroupValueRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Category groups the owner presets: admins may hide preset values and extend the group within its extension rule, but
 * never shrink or reshape it. The test data organization "Bühnefrei" (id 4) has one member per role: Alice (owner), Bob
 * (admin), John (treasurer) and Samantha (viewer).
 * <p>
 * Each test starts with a preset group "Konten" (rule {@code CHILDREN_ONLY}) holding the preset top-level values
 * "Einnahmen" (collecting only) with the preset child "Beitrag" and "Ausgaben", plus the own child "Eigene Spende"
 * under "Einnahmen", the own top-level value "Altlasten" with the own child "Alte Spende" and the own top-level value
 * "Sonstiges" (both from before the group became a preset); and a plain group "Projekte" with the value "Sommerfest".
 */
@QuarkusTest
@TestHTTPEndpoint(CategoryGroupResource.class)
class CategoryPresetTests {

    private static final String ALICE = "eb4123a3-b722-4798-9af5-8957f823657a";
    private static final String BOB = "00000000-0000-0000-0000-000000000023";
    private static final String JOHN = "1eed6a8e-a853-4597-b4c6-c4c2533546a0";
    private static final String SAMANTHA = "00000000-0000-0000-0000-000000000015";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    CategoryGroupRepository categoryGroupRepository;

    @Inject
    CategoryGroupValueRepository categoryGroupValueRepository;

    private Long rootBommelId;
    private Long presetGroupId;
    private Long plainGroupId;

    @BeforeEach
    void setup() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        QuarkusTransaction.requiringNew().run(() -> {
            Organization org = organizationRepository.findById(4L);
            Bommel root = org.getRootBommel();
            rootBommelId = root.id;

            CategoryGroup konten = group(org, root, "Konten");
            konten.setPreset(true);
            konten.setPresetSource(PresetSource.OWNER);
            konten.setExtensionRule(ExtensionRule.CHILDREN_ONLY);
            CategoryGroupValue einnahmen = value(konten, "Einnahmen", null, true);
            einnahmen.setBookable(false);
            value(konten, "Beitrag", einnahmen, true);
            value(konten, "Ausgaben", null, true);
            value(konten, "Eigene Spende", einnahmen, false);
            // own top-level values from before the group became a preset
            CategoryGroupValue altlasten = value(konten, "Altlasten", null, false);
            value(konten, "Alte Spende", altlasten, false);
            value(konten, "Sonstiges", null, false);
            categoryGroupRepository.persist(konten);
            presetGroupId = konten.getId();

            CategoryGroup projekte = group(org, root, "Projekte");
            value(projekte, "Sommerfest", null, false);
            categoryGroupRepository.persist(projekte);
            plainGroupId = projekte.getId();
        });
    }

    @AfterEach
    void cleanup() {
        // leave an empty database behind, as other test classes expect
        flyway.clean();
        flyway.migrate();
    }

    private static CategoryGroup group(Organization org, Bommel root, String name) {
        CategoryGroup group = new CategoryGroup();
        group.setName(name);
        group.setOrganization(org);
        group.setBommels(new java.util.HashSet<>(Set.of(root)));
        return group;
    }

    private static CategoryGroupValue value(CategoryGroup group, String text, CategoryGroupValue parent,
            boolean preset) {
        CategoryGroupValue value = new CategoryGroupValue(group, text, group.getValues().size());
        value.setParent(parent);
        value.setPreset(preset);
        group.getValues().add(value);
        return value;
    }

    private Long valueId(Long groupId, String text) {
        CategoryGroupValue value = load(groupId, text);
        return value == null ? null : value.getId();
    }

    private CategoryGroupValue load(Long groupId, String text) {
        return QuarkusTransaction.requiringNew()
                .call(() -> {
                    CategoryGroupValue v = categoryGroupValueRepository
                            .find("categoryGroup.id = ?1 and value = ?2", groupId, text)
                            .firstResult();
                    if (v != null && v.getParent() != null) {
                        v.getParent().getValue(); // initialise outside the transaction
                    }
                    return v;
                });
    }

    private ValidatableResponse updateValue(Long groupId, String text, Long parentId, boolean bookable,
            boolean hidden) {
        Map<String, Object> body = new HashMap<>();
        body.put("parentId", parentId);
        body.put("bookable", bookable);
        body.put("hidden", hidden);
        return given().contentType(ContentType.JSON)
                .body(body)
                .when()
                .put("/" + groupId + "/values/" + valueId(groupId, text))
                .then();
    }

    private ValidatableResponse addValues(Long groupId, Long parentId, String... values) {
        Map<String, Object> body = new HashMap<>();
        body.put("values", List.of(values));
        body.put("parentId", parentId);
        return given().contentType(ContentType.JSON).body(body).when().post("/" + groupId + "/values").then();
    }

    private ValidatableResponse updateGroup(Long groupId, String name, boolean required, List<Long> bommelIds) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("name", name, "required", required, "bommelIds", bommelIds,
                        "reopenAffectedTransactions", false))
                .when()
                .put("/" + groupId)
                .then();
    }

    private ValidatableResponse setGroupPreset(Long groupId, boolean preset, String rule) {
        Map<String, Object> body = new HashMap<>();
        body.put("preset", preset);
        body.put("extensionRule", rule);
        return given().contentType(ContentType.JSON).body(body).when().put("/" + groupId + "/preset").then();
    }

    private ValidatableResponse setValuePreset(Long groupId, String text, boolean preset) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("preset", preset))
                .when()
                .put("/" + groupId + "/values/" + valueId(groupId, text) + "/preset")
                .then();
    }

    private void setRule(ExtensionRule rule) {
        QuarkusTransaction.requiringNew()
                .run(() -> categoryGroupRepository.findById(presetGroupId).setExtensionRule(rule));
    }

    private static Map<String, Object> entry(String value, String parent) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("value", value);
        entry.put("parent", parent);
        return entry;
    }

    private ValidatableResponse importInto(String sourceKey, List<Map<String, Object>> values) {
        Map<String, Object> file = Map.of("formatVersion", 1, "sourceKey", sourceKey, "name", "Konten",
                "required", false, "values", values);
        return given().contentType(ContentType.JSON)
                .body(Map.of("file", file, "bommelIds", List.of(rootBommelId), "reopenAffectedTransactions", false))
                .when()
                .post("/import")
                .then();
    }

    private void giveSourceKey(Long groupId, String sourceKey) {
        QuarkusTransaction.requiringNew()
                .run(() -> categoryGroupRepository.findById(groupId).setSourceKey(sourceKey));
    }

    // ── the owner presets ──────────────────────────────────────────────────────

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE))
    void ownerPresetsAGroupWithARuleAndMarksValues() {
        setGroupPreset(plainGroupId, true, "CHILDREN_ONLY")
                .statusCode(200)
                .body("preset", is(true))
                .body("presetSource", is("OWNER"))
                .body("extensionRule", is("CHILDREN_ONLY"));

        setValuePreset(plainGroupId, "Sommerfest", true)
                .statusCode(200)
                .body("value", is("Sommerfest"))
                .body("preset", is(true));

        given().when()
                .get("/" + plainGroupId + "/values")
                .then()
                .statusCode(200)
                .body("items.find { it.value == 'Sommerfest' }.preset", is(true));

        given().when()
                .get()
                .then()
                .statusCode(200)
                .body("find { it.id == " + plainGroupId + " }.preset", is(true))
                .body("find { it.id == " + plainGroupId + " }.extensionRule", is("CHILDREN_ONLY"));
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE))
    void markingAChildMarksItsParentAndReleasingAParentReleasesItsChildren() {
        setValuePreset(presetGroupId, "Eigene Spende", true).statusCode(200);
        setValuePreset(presetGroupId, "Einnahmen", false).statusCode(200).body("preset", is(false));

        assertFalse(load(presetGroupId, "Einnahmen").isPreset());
        assertFalse(load(presetGroupId, "Beitrag").isPreset());
        assertFalse(load(presetGroupId, "Eigene Spende").isPreset());

        setValuePreset(presetGroupId, "Beitrag", true).statusCode(200);
        assertTrue(load(presetGroupId, "Einnahmen").isPreset());
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE))
    void valuesOfAGroupThatIsNoPresetCannotBeMarked() {
        setValuePreset(plainGroupId, "Sommerfest", true).statusCode(400);
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE))
    void releasingAGroupMakesEveryValueOwn() {
        setGroupPreset(presetGroupId, false, null)
                .statusCode(200)
                .body("preset", is(false))
                .body("presetSource", is((String) null))
                .body("extensionRule", is("FREE"));

        assertFalse(load(presetGroupId, "Einnahmen").isPreset());
        assertFalse(load(presetGroupId, "Beitrag").isPreset());
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = ALICE))
    void theOwnerKeepsChangingAPresetGroup() {
        updateGroup(presetGroupId, "Konten 2027", true, List.of(rootBommelId)).statusCode(200);
        addValues(presetGroupId, null, "Rücklagen").statusCode(200);
        updateValue(presetGroupId, "Ausgaben", null, false, false).statusCode(200);
        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Ausgaben"))
                .then()
                .statusCode(204);
        setGroupPreset(presetGroupId, true, "NONE").statusCode(200).body("extensionRule", is("NONE"));
    }

    // ── admins within the rule ─────────────────────────────────────────────────

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void adminHidesAndShowsAPresetValue() {
        updateValue(presetGroupId, "Beitrag", valueId(presetGroupId, "Einnahmen"), true, true)
                .statusCode(200)
                .body("hidden", is(true))
                .body("preset", is(true));
        updateValue(presetGroupId, "Beitrag", valueId(presetGroupId, "Einnahmen"), true, false)
                .statusCode(200)
                .body("hidden", is(false));
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void adminCannotDeleteMoveOrChangeBookableOfAPresetValue() {
        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Beitrag"))
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));

        updateValue(presetGroupId, "Beitrag", null, true, false)
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        updateValue(presetGroupId, "Beitrag", valueId(presetGroupId, "Ausgaben"), true, false)
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        updateValue(presetGroupId, "Einnahmen", null, true, false)
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));

        CategoryGroupValue beitrag = load(presetGroupId, "Beitrag");
        assertNotNull(beitrag);
        assertEquals("Einnahmen", beitrag.getParent().getValue());
        assertTrue(beitrag.isBookable());
        assertFalse(load(presetGroupId, "Einnahmen").isBookable());
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void adminCannotMarkOrReleasePresets() {
        setGroupPreset(presetGroupId, false, null).statusCode(403);
        setValuePreset(presetGroupId, "Eigene Spende", true).statusCode(403);
        setGroupPreset(plainGroupId, true, "FREE").statusCode(403);
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void childrenOnlyRefusesANewTopLevelValueButAllowsChildrenUnderPresetOnes() {
        addValues(presetGroupId, null, "Rücklagen")
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        assertNull(valueId(presetGroupId, "Rücklagen"));

        addValues(presetGroupId, valueId(presetGroupId, "Ausgaben"), "Porto").statusCode(200);
        CategoryGroupValue porto = load(presetGroupId, "Porto");
        assertEquals("Ausgaben", porto.getParent().getValue());
        assertFalse(porto.isPreset());
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void adminDeletesAndMovesOwnValuesWithinTheRule() {
        updateValue(presetGroupId, "Eigene Spende", valueId(presetGroupId, "Ausgaben"), true, false)
                .statusCode(200);
        updateValue(presetGroupId, "Eigene Spende", null, true, false)
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        updateValue(presetGroupId, "Eigene Spende", valueId(presetGroupId, "Ausgaben"), false, true)
                .statusCode(200);

        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Eigene Spende"))
                .then()
                .statusCode(204);
        assertNull(valueId(presetGroupId, "Eigene Spende"));
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void noneRefusesEveryAddition() {
        setRule(ExtensionRule.NONE);

        addValues(presetGroupId, null, "Rücklagen")
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        addValues(presetGroupId, valueId(presetGroupId, "Ausgaben"), "Porto")
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        updateValue(presetGroupId, "Eigene Spende", valueId(presetGroupId, "Ausgaben"), true, false)
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));

        // hiding stays possible
        updateValue(presetGroupId, "Ausgaben", null, true, true).statusCode(200);
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void freeAllowsOwnTopLevelValues() {
        setRule(ExtensionRule.FREE);

        addValues(presetGroupId, null, "Rücklagen").statusCode(200);
        updateValue(presetGroupId, "Eigene Spende", null, true, false).statusCode(200);
        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Ausgaben"))
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void adminCannotChangeOrDeleteAPresetGroup() {
        updateGroup(presetGroupId, "Andere Konten", false, List.of(rootBommelId))
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        updateGroup(presetGroupId, "Konten", true, List.of(rootBommelId))
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        updateGroup(presetGroupId, "Konten", false, List.of())
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));
        given().when()
                .delete("/" + presetGroupId)
                .then()
                .statusCode(409)
                .body("code", is("PRESET_LOCKED"));

        // sending the group unchanged is no change
        updateGroup(presetGroupId, "Konten", false, List.of(rootBommelId)).statusCode(200);

        CategoryGroup konten = QuarkusTransaction.requiringNew().call(() -> {
            CategoryGroup g = categoryGroupRepository.findById(presetGroupId);
            g.getBommels().size();
            return g;
        });
        assertEquals("Konten", konten.getName());
        assertFalse(konten.isRequired());
        assertEquals(1, konten.getBommels().size());
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void importingIntoAPresetGroupFollowsTheRule() {
        giveSourceKey(presetGroupId, "konten-1");

        importInto("konten-1", List.of(entry("Einnahmen", null), entry("Zuschuss", "Einnahmen"),
                entry("Rücklagen", null)))
                        .statusCode(409)
                        .body("code", is("EXTENSION_NOT_ALLOWED"));
        assertNull(valueId(presetGroupId, "Zuschuss"));

        importInto("konten-1", List.of(entry("Einnahmen", null), entry("Zuschuss", "Einnahmen")))
                .statusCode(200)
                .body("addedValues", is(1));
        assertFalse(load(presetGroupId, "Zuschuss").isPreset());
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void adminNowManagesGroupsThatAreNoPreset() {
        updateGroup(plainGroupId, "Projekte 2027", true, List.of(rootBommelId)).statusCode(200);
        addValues(plainGroupId, null, "Weihnachtsfeier").statusCode(200);
        updateValue(plainGroupId, "Sommerfest", valueId(plainGroupId, "Weihnachtsfeier"), false, true)
                .statusCode(200);
        given().when()
                .delete("/" + plainGroupId + "/values/" + valueId(plainGroupId, "Sommerfest"))
                .then()
                .statusCode(204);

        int created = given().contentType(ContentType.JSON)
                .body(Map.of("name", "Kostenstelle", "required", false, "bommelIds", List.of(rootBommelId),
                        "values", List.of(entry("A", null)), "reopenAffectedTransactions", false))
                .when()
                .post()
                .then()
                .statusCode(201)
                .body("preset", is(false))
                .body("extensionRule", is("FREE"))
                .extract()
                .path("id");
        given().when().delete("/" + created).then().statusCode(204);
        given().when().delete("/" + plainGroupId).then().statusCode(204);
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void childrenOnlyAllowsChildrenUnderOwnTopLevelValues() {
        addValues(presetGroupId, valueId(presetGroupId, "Altlasten"), "Alte Miete").statusCode(200);
        assertEquals("Altlasten", load(presetGroupId, "Alte Miete").getParent().getValue());

        setRule(ExtensionRule.NONE);
        addValues(presetGroupId, valueId(presetGroupId, "Altlasten"), "Alter Zins")
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void childrenOnlyMovesAnOwnTopLevelValueUnderAPresetOneButNotBack() {
        updateValue(presetGroupId, "Sonstiges", valueId(presetGroupId, "Ausgaben"), true, false).statusCode(200);
        assertEquals("Ausgaben", load(presetGroupId, "Sonstiges").getParent().getValue());

        updateValue(presetGroupId, "Sonstiges", null, true, false)
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
    }

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void deletingAnOwnParentWouldMoveItsChildrenToTheTopLevel() {
        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Altlasten"))
                .then()
                .statusCode(409)
                .body("code", is("EXTENSION_NOT_ALLOWED"));
        assertNotNull(valueId(presetGroupId, "Altlasten"));

        // an own top-level value without children goes
        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Sonstiges"))
                .then()
                .statusCode(204);

        setRule(ExtensionRule.FREE);
        given().when()
                .delete("/" + presetGroupId + "/values/" + valueId(presetGroupId, "Altlasten"))
                .then()
                .statusCode(204);
        assertNull(load(presetGroupId, "Alte Spende").getParent());
    }

    // ── the database keeps preset and source together ──────────────────────────

    @Test
    void aPresetGroupWithoutSourceIsRefusedByTheDatabase() {
        assertThrows(Exception.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            Organization org = organizationRepository.findById(4L);
            CategoryGroup group = group(org, org.getRootBommel(), "Ohne Quelle");
            group.setPreset(true);
            categoryGroupRepository.persistAndFlush(group);
        }));
        assertThrows(Exception.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            CategoryGroup konten = categoryGroupRepository.findById(presetGroupId);
            konten.setPresetSource(null);
            categoryGroupRepository.flush();
        }));
        assertThrows(Exception.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            CategoryGroup projekte = categoryGroupRepository.findById(plainGroupId);
            projekte.setPresetSource(PresetSource.OWNER);
            categoryGroupRepository.flush();
        }));
        CategoryGroup konten = QuarkusTransaction.requiringNew()
                .call(() -> categoryGroupRepository.findById(presetGroupId));
        assertEquals(PresetSource.OWNER, konten.getPresetSource());
    }

    // ── no change for those without the permission ─────────────────────────────

    @Test
    @TestSecurity(user = "jdoe@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = JOHN))
    void treasurerStillCannotManageCategories() {
        addValues(plainGroupId, null, "Weihnachtsfeier").statusCode(403);
        updateValue(presetGroupId, "Ausgaben", null, true, true).statusCode(403);
        setGroupPreset(plainGroupId, true, "FREE").statusCode(403);
        setValuePreset(presetGroupId, "Eigene Spende", true).statusCode(403);
    }

    @Test
    @TestSecurity(user = "samantha1284@net-mail.none")
    @OidcSecurity(claims = @Claim(key = "sub", value = SAMANTHA))
    void viewerStillOnlyViews() {
        given().when().get().then().statusCode(200).body("preset", hasItem(true));
        addValues(plainGroupId, null, "Weihnachtsfeier").statusCode(403);
        given().when().delete("/" + plainGroupId).then().statusCode(403);
        setGroupPreset(plainGroupId, true, "FREE").statusCode(403);
    }

    // ── existing data ──────────────────────────────────────────────────────────

    @Test
    @TestSecurity(user = "bob@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = BOB))
    void groupsCreatedByHandFromTemplatesOrImportsAreNoPreset() {
        importInto("fremd-1", List.of(entry("Einnahmen", null), entry("Beitrag", "Einnahmen")))
                .statusCode(200)
                .body("created", is(true))
                .body("group.preset", is(false))
                .body("group.extensionRule", is("FREE"));

        given().when()
                .get()
                .then()
                .statusCode(200)
                .body("findAll { it.id != " + presetGroupId + " }.preset", everyItem(is(false)))
                .body("findAll { it.id != " + presetGroupId + " }.extensionRule", everyItem(is("FREE")))
                .body("findAll { it.id != " + presetGroupId + " }.presetSource", everyItem(is((String) null)));

        given().when()
                .get("/" + plainGroupId + "/values")
                .then()
                .statusCode(200)
                .body("items.preset", everyItem(is(false)));
    }
}
