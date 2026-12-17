package app.hopps.reimbursement.api;

import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.document.domain.Document;
import app.hopps.document.domain.UploadChannel;
import app.hopps.document.repository.DocumentRepository;
import app.hopps.document.service.DocumentAnalysisService;
import app.hopps.member.repository.MemberRepository;
import app.hopps.reimbursement.domain.ReimbursementStatus;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import app.hopps.uploadlink.service.UploadLinkService;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;

/**
 * The reimbursement workflow (Auslagen): a receipt submitted as privately paid is reimbursed or rejected by the person
 * responsible for its bommel or by someone who keeps the books.
 */
@QuarkusTest
class ReimbursementResourceTest {
    private static final long KIOSK = 24;
    private static final long ROOMS = 25;
    private static final long SAMANTHA = 15;
    private static final String IBAN = "DE89 3704 0044 0532 0130 00";
    private static final String PAYEE_MAIL = "max@example.test";

    @InjectMock
    DocumentAnalysisService analysisServiceMock;

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    UploadLinkService uploadLinkService;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    MemberRepository memberRepository;

    @Inject
    DocumentRepository documentRepository;

    @Inject
    MockMailbox mailbox;

    @BeforeEach
    void setup() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        mailbox.clear();
        doNothing().when(analysisServiceMock).analyzeAsync(anyLong());
    }

    private String createLink(long bommelId) {
        return QuarkusTransaction.requiringNew()
                .call(() -> uploadLinkService
                        .regenerate(bommelRepository.findById(bommelId), null, "alice@example.test")
                        .getToken());
    }

    private void makeSamanthaResponsibleFor(long bommelId) {
        QuarkusTransaction.requiringNew().run(() -> {
            Bommel bommel = bommelRepository.findById(bommelId);
            bommel.setResponsibleMember(memberRepository.findById(SAMANTHA));
        });
    }

    private static byte[] pdf(String marker) {
        return ("%PDF-1.4\n% " + marker + "\n").getBytes(StandardCharsets.US_ASCII);
    }

    /** Submits a privately paid receipt through the bommel's upload link and returns the new document's id. */
    private long submitPrivatelyPaid(long bommelId, String marker) {
        given().contentType(MediaType.MULTIPART_FORM_DATA)
                .multiPart("file", "beleg.pdf", pdf(marker), "application/pdf")
                .multiPart("name", "Max Mustermann")
                .multiPart("privatelyPaid", "true")
                .multiPart("iban", IBAN)
                .multiPart("email", PAYEE_MAIL)
                .when()
                .post("/public/upload-links/{token}", createLink(bommelId))
                .then()
                .statusCode(201);
        return QuarkusTransaction.requiringNew()
                .call(() -> documentRepository.find("uploadChannel = ?1 order by id desc", UploadChannel.UPLOAD_LINK)
                        .firstResult()
                        .getId());
    }

    private List<Mail> awaitMails(String to) throws InterruptedException {
        List<Mail> mails = List.of();
        for (int i = 0; i < 50 && mails.isEmpty(); i++) {
            mails = mailbox.getMailsSentTo(to);
            Thread.sleep(100);
        }
        return mails;
    }

    @Test
    void privatelyPaidSubmissionOpensAReimbursementAndTellsTheOwnersAndTheBoard() throws InterruptedException {
        long documentId = submitPrivatelyPaid(KIOSK, "opens");

        QuarkusTransaction.requiringNew().run(() -> {
            Document document = documentRepository.findById(documentId);
            assertEquals(ReimbursementStatus.OPEN, document.getReimbursement().getStatus());
            assertEquals("Max Mustermann", document.getReimbursement().getPayeeName());
            assertEquals("DE89370400440532013000", document.getReimbursement().getIban());
            assertEquals(PAYEE_MAIL, document.getReimbursement().getEmail());
            assertTrue(document.isPrivatelyPaid());
        });

        // The Kiosk has nobody responsible: owner (Alice) and board (Bob) are told, the treasurer is not.
        List<Mail> mails = awaitMails("alice@example.test");
        assertEquals(1, mails.size());
        assertTrue(mails.get(0).getSubject().startsWith("Neue Auslage zur Erstattung"));
        assertTrue(mails.get(0).getText().contains("Kiosk"));
        assertTrue(mails.get(0).getText().contains("http://localhost:5173/reimbursements"));
        assertEquals(1, awaitMails("bob@example.test").size());
        assertTrue(mailbox.getMailsSentTo("jdoe@example.test").isEmpty());
    }

    @Test
    void theResponsiblePersonOfTheBommelOrOneAboveIsToldInstead() throws InterruptedException {
        makeSamanthaResponsibleFor(23);
        submitPrivatelyPaid(KIOSK, "responsible");

        assertEquals(1, awaitMails("samantha1284@net-mail.none").size());
        assertTrue(mailbox.getMailsSentTo("alice@example.test").isEmpty());
    }

    @Test
    void privatelyPaidSubmissionNeedsAValidIban() {
        String token = createLink(KIOSK);
        given().contentType(MediaType.MULTIPART_FORM_DATA)
                .multiPart("file", "beleg.pdf", pdf("no-iban"), "application/pdf")
                .multiPart("name", "Max")
                .multiPart("privatelyPaid", "true")
                .when()
                .post("/public/upload-links/{token}", token)
                .then()
                .statusCode(400);
        given().contentType(MediaType.MULTIPART_FORM_DATA)
                .multiPart("file", "beleg.pdf", pdf("bad-iban"), "application/pdf")
                .multiPart("name", "Max")
                .multiPart("privatelyPaid", "true")
                .multiPart("iban", "DE00 1234")
                .when()
                .post("/public/upload-links/{token}", token)
                .then()
                .statusCode(400);
        assertEquals(0L, QuarkusTransaction.requiringNew()
                .call(() -> documentRepository.count("uploadChannel", UploadChannel.UPLOAD_LINK)));
    }

    @Test
    @TestSecurity(user = "jdoe@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = "1eed6a8e-a853-4597-b4c6-c4c2533546a0"))
    void treasurerReimbursesAndThePayeeIsTold() throws InterruptedException {
        long documentId = submitPrivatelyPaid(KIOSK, "reimburse");

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"reimbursedOn\": \"2026-12-01\"}")
                .when()
                .post("/reimbursements/{id}/reimburse", documentId)
                .then()
                .statusCode(200)
                .body("status", equalTo("REIMBURSED"))
                .body("reimbursedOn", equalTo("2026-12-01"))
                .body("decidedBy", equalTo("Jdoe Mustermann"))
                .body("iban", equalTo("DE89370400440532013000"));

        List<Mail> mails = awaitMails(PAYEE_MAIL);
        assertEquals(1, mails.size());
        assertTrue(mails.get(0).getText().contains("01.12.2026 erstattet"));

        // Decided once: a second decision is refused until it is reopened.
        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"reason\": \"zu spät\"}")
                .when()
                .post("/reimbursements/{id}/reject", documentId)
                .then()
                .statusCode(409);
        given().when()
                .post("/reimbursements/{id}/reopen", documentId)
                .then()
                .statusCode(200)
                .body("status", equalTo("OPEN"))
                .body("reimbursedOn", nullValue());
    }

    @Test
    @TestSecurity(user = "jdoe@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = "1eed6a8e-a853-4597-b4c6-c4c2533546a0"))
    void rejectingNeedsAReasonThatThePayeeIsTold() throws InterruptedException {
        long documentId = submitPrivatelyPaid(KIOSK, "reject");

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"reason\": \"  \"}")
                .when()
                .post("/reimbursements/{id}/reject", documentId)
                .then()
                .statusCode(400);
        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"reason\": \"Nicht mit dem Vorstand abgesprochen\"}")
                .when()
                .post("/reimbursements/{id}/reject", documentId)
                .then()
                .statusCode(200)
                .body("status", equalTo("REJECTED"))
                .body("rejectReason", equalTo("Nicht mit dem Vorstand abgesprochen"));

        List<Mail> mails = awaitMails(PAYEE_MAIL);
        assertEquals(1, mails.size());
        assertTrue(mails.get(0).getText().contains("Begründung: Nicht mit dem Vorstand abgesprochen"));
    }

    @Test
    @TestSecurity(user = "samantha1284@net-mail.none")
    @OidcSecurity(claims = @Claim(key = "sub", value = "00000000-0000-0000-0000-000000000015"))
    void aReaderDecidesOnlyForTheBommelsTheyAreResponsibleFor() {
        makeSamanthaResponsibleFor(KIOSK);
        long kioskReceipt = submitPrivatelyPaid(KIOSK, "kiosk");
        long roomsReceipt = submitPrivatelyPaid(ROOMS, "rooms");

        // Only where she may decide does she see the payee's IBAN and address.
        given().when()
                .get("/reimbursements?status=OPEN")
                .then()
                .statusCode(200)
                .body("$", hasSize(2))
                .body("find { it.documentId == %d }.canDecide".formatted(kioskReceipt), equalTo(true))
                .body("find { it.documentId == %d }.iban".formatted(kioskReceipt), equalTo("DE89370400440532013000"))
                .body("find { it.documentId == %d }.canDecide".formatted(roomsReceipt), equalTo(false))
                .body("find { it.documentId == %d }.iban".formatted(roomsReceipt), nullValue())
                .body("find { it.documentId == %d }.email".formatted(roomsReceipt), nullValue());

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .when()
                .post("/reimbursements/{id}/reimburse", roomsReceipt)
                .then()
                .statusCode(403);
        given().contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .when()
                .post("/reimbursements/{id}/reimburse", kioskReceipt)
                .then()
                .statusCode(200)
                .body("status", equalTo("REIMBURSED"))
                .body("reimbursedOn", equalTo(LocalDate.now().toString()));
    }

    @Test
    @TestSecurity(user = "jdoe@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = "1eed6a8e-a853-4597-b4c6-c4c2533546a0"))
    void payeeCanBeCorrectedWhileOpen() {
        long documentId = submitPrivatelyPaid(KIOSK, "payee");

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"payeeName\": \"Erika Mustermann\", \"iban\": \"not valid\"}")
                .when()
                .put("/reimbursements/{id}/payee", documentId)
                .then()
                .statusCode(400);
        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"payeeName\": \"Erika Mustermann\", \"iban\": \"AT611904300234573201\"}")
                .when()
                .put("/reimbursements/{id}/payee", documentId)
                .then()
                .statusCode(200)
                .body("payeeName", equalTo("Erika Mustermann"))
                .body("iban", equalTo("AT611904300234573201"))
                .body("email", nullValue());
    }

    @Test
    @TestSecurity(user = "alice@example.test")
    @OidcSecurity(claims = @Claim(key = "sub", value = "eb4123a3-b722-4798-9af5-8957f823657a"))
    void markingAReceiptPrivatelyPaidInTheAppOpensAReimbursementAndUnmarkingDropsIt() throws InterruptedException {
        long documentId = QuarkusTransaction.requiringNew().call(() -> {
            Document document = new Document();
            document.setOrganization(bommelRepository.getOrganization(bommelRepository.findById(KIOSK)));
            document.setBommel(bommelRepository.findById(KIOSK));
            document.setName("Getränke");
            document.setUploadedBy("alice@example.test");
            documentRepository.persist(document);
            return document.getId();
        });

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"privatelyPaid\": true}")
                .when()
                .patch("/documents/{id}", documentId)
                .then()
                .statusCode(200)
                .body("reimbursementStatus", equalTo("OPEN"));
        // Alice marked it herself: only the board is told.
        assertEquals(1, awaitMails("bob@example.test").size());
        assertTrue(mailbox.getMailsSentTo("alice@example.test").isEmpty());

        given().contentType(MediaType.APPLICATION_JSON)
                .body("{\"privatelyPaid\": false}")
                .when()
                .patch("/documents/{id}", documentId)
                .then()
                .statusCode(200)
                .body("reimbursementStatus", nullValue());
        QuarkusTransaction.requiringNew()
                .run(() -> assertNull(documentRepository.findById(documentId).getReimbursement().getStatus()));
    }
}
