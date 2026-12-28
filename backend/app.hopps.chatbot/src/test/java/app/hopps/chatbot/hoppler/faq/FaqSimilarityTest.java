package app.hopps.chatbot.hoppler.faq;

import app.hopps.chatbot.hoppler.faq.service.FaqEmbeddings;
import app.hopps.chatbot.hoppler.shared.embedding.EmbeddingService;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Finding entries that ask almost the same, by meaning (ADR 0008). Needs the model, see the download script. */
@QuarkusTest
@TestSecurity(user = "team", roles = "admin")
@OidcSecurity(claims = @Claim(key = "email", value = "team@hopps.app"))
class FaqSimilarityTest {

    @Inject
    EmbeddingService embeddings;

    @Inject
    FaqEmbeddings faqEmbeddings;

    @BeforeEach
    void modelAndVectors() {
        assumeTrue(embeddings.available(), "run scripts/download-embedding-model.sh");
        faqEmbeddings.fillMissing();
    }

    private static io.restassured.response.ValidatableResponse similar(String q) {
        return given().queryParam("q", q).get("/admin/faq/similar").then().statusCode(200);
    }

    @Test
    void findsTheEntryByMeaningWithOtherWords() {
        similar("Gibt es hopps kostenlos?")
                .body("[0].id", equalTo("kosten"))
                .body("[0].score", greaterThanOrEqualTo(0.45f));
    }

    @Test
    void namesThePhraseThatCameClosest() {
        similar("Was kostet hopps?")
                .body("[0].id", equalTo("kosten"))
                .body("[0].phrase", equalTo("Was kostet hopps?"))
                .body("[0].score", equalTo(1.0f));
    }

    @Test
    void nothingMatchesAnUnrelatedText() {
        similar("Wie backe ich einen Kuchen?").body("$", empty());
    }

    @Test
    void anEmptyTextFindsNothing() {
        given().get("/admin/faq/similar").then().statusCode(200).body("$", empty());
        similar("   ").body("$", empty());
    }

    @Test
    void listsFiveEntriesAtMostBestFirst() {
        similar("Wie fange ich mit dem Verein an?")
                .body("size()", lessThanOrEqualTo(5))
                .body("score", everyItem(greaterThanOrEqualTo(0.45f)));
    }

    @Test
    void leavesOutTheEntryBeingEdited() {
        given().queryParam("q", "Was kostet hopps?")
                .queryParam("exclude", "kosten")
                .get("/admin/faq/similar")
                .then()
                .statusCode(200)
                .body("id", not(hasItem("kosten")));
    }

    @Test
    void aNewEntryIsFoundRightAfterSavingAndAWithdrawnOneIsNot() {
        String id = "test-" + UUID.randomUUID().toString().substring(0, 8);
        given().contentType(ContentType.JSON)
                .body(Map.of("id", id, "topic", "BOMMEL",
                        "question", "Wie ordne ich Kassenbelege einer Veranstaltung zu?",
                        "variants", List.of("Belege einem Fest zuordnen"), "channels", List.of(),
                        "answerDe", "Im Beleg die Veranstaltung wählen.", "answerEn",
                        "Choose the event in the receipt."))
                .post("/admin/faq")
                .then()
                .statusCode(201);

        similar("Kassenbelege einer Veranstaltung zuordnen").body("id", hasItem(id));

        given().delete("/admin/faq/" + id).then().statusCode(200);
        similar("Kassenbelege einer Veranstaltung zuordnen").body("id", not(hasItem(id)));
    }

    @Test
    void changingTheQuestionMovesTheVectors() {
        String id = "test-" + UUID.randomUUID().toString().substring(0, 8);
        var entry = new java.util.HashMap<String, Object>(Map.of("id", id, "topic", "BOMMEL",
                "question", "Wie lösche ich ein Konto?", "variants", List.of(), "channels", List.of(),
                "answerDe", "Im Kontomenü löschen.", "answerEn", "Delete it in the account menu."));
        given().contentType(ContentType.JSON).body(entry).post("/admin/faq").then().statusCode(201);
        similar("Wie lösche ich ein Konto?").body("id", hasItem(id));

        entry.put("question", "Wie exportiere ich Daten als Excel?");
        given().contentType(ContentType.JSON).body(entry).put("/admin/faq/" + id).then().statusCode(200);

        similar("Wie exportiere ich Daten als Excel?").body("find { it.id == '" + id + "' }.score", equalTo(1.0f));
        similar("Wie lösche ich ein Konto?").body("find { it.id == '" + id + "' }", equalTo(null));
    }
}
