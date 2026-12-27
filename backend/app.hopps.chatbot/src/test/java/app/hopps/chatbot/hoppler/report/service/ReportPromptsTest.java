package app.hopps.chatbot.hoppler.report.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The report assistant may only name areas that exist in the menu of hopps. */
class ReportPromptsTest {

    private static String prompt() throws IOException {
        try (var in = ReportPromptsTest.class.getClassLoader()
                .getResourceAsStream("hoppler/prompts/report-assistant.txt")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theAssistantKnowsTheRealMenuEntries() throws IOException {
        for (String entry : new String[] { "Dashboard", "Belege", "Bommel Struktur", "Transaktionen", "Konten",
                "Kategorien", "Berichte", "Einstellungen", "Profil" }) {
            assertTrue(prompt().contains(entry), entry);
        }
    }

    @Test
    void theAssistantIsToldNotToInventAreas() throws IOException {
        assertTrue(prompt().contains("keine Buchhaltung und keine Mitglieder"));
    }
}
