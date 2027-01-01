package app.hopps.whatsapp.api;

import app.hopps.member.domain.Role;
import app.hopps.member.repository.MemberRepository;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.whatsapp.client.ChatbotClient;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * A viewer sees the WhatsApp contacts of a bommel but may not change them. Emanuel (member 2) is made a viewer of
 * buehnefrei-ev.
 */
@QuarkusTest
@TestSecurity(user = "emanuel_urban@domain.none")
@OidcSecurity(claims = @Claim(key = "sub", value = WhatsAppContactViewerTest.EMANUEL))
class WhatsAppContactViewerTest {
    static final String EMANUEL = "00000000-0000-0000-0000-000000000002";
    private static final String BUEHNEFREI = "buehnefrei-ev";
    private static final String CONTACTS = "/v/" + BUEHNEFREI + "/whatsapp-contacts/24";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationRepository organizationRepository;

    @InjectMock
    @RestClient
    ChatbotClient chatbotClient;

    @BeforeEach
    void setup() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        QuarkusTransaction.requiringNew()
                .run(() -> memberRepository.findByKeycloakId(EMANUEL)
                        .addOrganization(organizationRepository.findBySlug(BUEHNEFREI), Role.VIEWER));
    }

    @Test
    void mayListButNotInviteResendOrRemove() {
        given().when().get(CONTACTS).then().statusCode(200);

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"name\":\"Anna\",\"phoneNumber\":\"+4917612345678\"}")
                .when()
                .post(CONTACTS)
                .then()
                .statusCode(403);
        given().when().post(CONTACTS + "/1/resend").then().statusCode(403);
        given().when().delete(CONTACTS + "/1").then().statusCode(403);
        verify(chatbotClient, never()).sendInvitation(any());
    }
}
