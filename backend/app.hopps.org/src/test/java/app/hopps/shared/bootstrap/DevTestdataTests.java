package app.hopps.shared.bootstrap;

import app.hopps.member.domain.MemberOrganization;
import app.hopps.member.domain.Role;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.repository.VerbandManagerRepository;
import app.hopps.verband.repository.VerbandRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dev data loads, and with it the sample association: alice manages "Landesverband Beispiel" and through it "Bezirk
 * Nord"; Grünes Herz and Kältekrieger belong to them and have no owners any more, Bühnefrei stays alice's own.
 */
@QuarkusTest
@TestProfile(DevTestdataProfile.class)
@TestSecurity(user = "alice@example.test")
@OidcSecurity(claims = @Claim(key = "sub", value = "eb4123a3-b722-4798-9af5-8957f823657a"))
class DevTestdataTests {

    private static final long ALICE = 21;

    @Inject
    VerbandRepository verbandRepository;

    @Inject
    VerbandManagerRepository verbandManagerRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @Test
    @DisplayName("loads the sample association with its district, organizations and manager")
    void loadsTheSampleAssociation() {
        QuarkusTransaction.requiringNew().run(() -> {
            Verband landesverband = verbandRepository.findBySlug("landesverband-beispiel");
            Verband bezirk = verbandRepository.findBySlug("bezirk-nord");
            assertNull(landesverband.getParent());
            assertEquals(landesverband.getId(), bezirk.getParent().getId());
            assertEquals(landesverband.getId(),
                    organizationRepository.findBySlug("gruenes-herz-ev").getVerband().getId());
            assertEquals(bezirk.getId(), organizationRepository.findBySlug("kaeltekrieger").getVerband().getId());
            assertNull(organizationRepository.findBySlug("buehnefrei-ev").getVerband());
            assertEquals(1L, verbandManagerRepository.count("verband.id = ?1 and member.id = ?2",
                    landesverband.getId(), ALICE));
            assertEquals(0L, MemberOrganization.count("organization.verband is not null and role = ?1", Role.OWNER));
            assertEquals(Role.OWNER, MemberOrganization
                    .<MemberOrganization> find("member.id = ?1 and organization.slug = ?2", ALICE, "buehnefrei-ev")
                    .firstResult()
                    .getRole());

            // New associations get ids after the sample ones; the id is handed out on persisting.
            Verband created = new Verband("Neu", "neu", null);
            verbandRepository.persist(created);
            assertTrue(created.getId() > bezirk.getId(), "id " + created.getId());
            verbandRepository.delete(created);
        });

        given().get("/verbaende/mine")
                .then()
                .statusCode(200)
                .body("slug", contains("bezirk-nord", "landesverband-beispiel"));
        given().get("/v/kaeltekrieger/organization/my").then().statusCode(200).body("slug", is("kaeltekrieger"));
    }
}
