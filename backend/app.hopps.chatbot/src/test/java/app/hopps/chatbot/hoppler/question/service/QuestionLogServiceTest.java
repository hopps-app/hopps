package app.hopps.chatbot.hoppler.question.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestionLogServiceTest {

    @Test
    void aPlainSummaryIsKept() {
        assertEquals("Wie wird ein Beleg hochgeladen", QuestionLogService.clean("  Wie wird ein Beleg hochgeladen "));
    }

    @Test
    void emailAddressesAreRemoved() {
        assertEquals("Frage von [entfernt] zu Belegen",
                QuestionLogService.clean("Frage von anna@example.org zu Belegen"));
    }

    @Test
    void longNumbersAreRemoved() {
        assertEquals("Konto DE[entfernt] ist falsch",
                QuestionLogService.clean("Konto DE89 3704 0044 0532 0130 00 ist falsch"));
        assertEquals("Rechnung [entfernt] fehlt", QuestionLogService.clean("Rechnung 2026-12-0042 fehlt"));
    }

    @Test
    void shortNumbersStay() {
        assertEquals("Seite 12 von 3", QuestionLogService.clean("Seite 12 von 3"));
    }

    @Test
    void nullBecomesEmpty() {
        assertEquals("", QuestionLogService.clean(null));
    }
}
