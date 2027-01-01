package app.hopps.whatsapp.api;

import app.hopps.bommel.repository.BommelRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.shared.security.InternalApiFilter;
import app.hopps.whatsapp.client.ChatbotClient;
import app.hopps.whatsapp.service.WhatsAppContactService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * With {@code hopps.whatsapp.enabled=false}, the default outside tests, WhatsApp does not exist. All requests here
 * succeed when it is switched on (see {@link WhatsAppContactResourceTest}, {@link InternalWhatsAppResourceTest}).
 */
@QuarkusTest
@TestProfile(WhatsAppDisabledTest.Disabled.class)
@TestSecurity(user = "alice@example.test")
@OidcSecurity(claims = @Claim(key = "sub", value = "eb4123a3-b722-4798-9af5-8957f823657a"))
class WhatsAppDisabledTest {
    private static final long KIOSK = 24;
    private static final String PHONE = "4917612345678";

    public static class Disabled implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("hopps.whatsapp.enabled", "false");
        }
    }

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    WhatsAppContactService contactService;

    @Inject
    BommelRepository bommelRepository;

    @InjectMock
    @RestClient
    ChatbotClient chatbotClient;

    @BeforeEach
    void setup() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
    }

    @Test
    void tellsTheSpaToHideIt() {
        given().when().get("/instance").then().statusCode(200).body("whatsAppEnabled", is(false));
    }

    @Test
    void contactsCannotBeListedOrInvited() {
        given().when().get("/whatsapp-contacts/{b}", KIOSK).then().statusCode(404);
        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Anna\",\"phoneNumber\":\"+" + PHONE + "\"}")
                .when()
                .post("/whatsapp-contacts/{b}", KIOSK)
                .then()
                .statusCode(404);
        verify(chatbotClient, never()).sendInvitation(any());
    }

    @Test
    void internalApiIsOffEvenWithTheToken() {
        String invitation = QuarkusTransaction.requiringNew()
                .call(() -> contactService
                        .invite(bommelRepository.findById(KIOSK), "Anna", "+" + PHONE, "Alice", "alice")
                        .getInvitationToken());

        given().header(InternalApiFilter.HEADER, "dev-internal-token")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"phoneNumber\":\"" + PHONE + "\"}")
                .when()
                .post("/internal/whatsapp/invitations/{t}/accept", invitation)
                .then()
                .statusCode(404);
    }
}
