package com.proctor.report;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportConfigTest {

    @Test
    void withoutEnvironmentVariablesThereIsNoKeyAndTheDefaultModelIsUsed() {
        ReportConfig c = ReportConfig.fromEnvironment(Map.of());

        assertFalse(c.hasApiKey());
        assertEquals(ReportConfig.DEFAULT_MODEL, c.model());
        assertFalse(c.includeCandidateName());
    }

    @Test
    void readsTheKeyTheModelAndTheNameOption() {
        ReportConfig c = ReportConfig.fromEnvironment(Map.of("GEMINI_API_KEY", " abc ", "GEMINI_MODEL", "my-model",
                "PROCTOR_REPORT_INCLUDE_NAME", "TRUE"));

        assertTrue(c.hasApiKey());
        assertEquals("abc", c.apiKey());
        assertEquals("my-model", c.model());
        assertTrue(c.includeCandidateName());
    }

    @Test
    void aBlankKeyCountsAsNoKey() {
        assertFalse(ReportConfig.fromEnvironment(Map.of("GEMINI_API_KEY", "   ")).hasApiKey());
    }

    @Test
    void theKeyIsHiddenInTheTextForm() {
        String text = ReportConfig.fromEnvironment(Map.of("GEMINI_API_KEY", "SECRET-KEY-VALUE")).toString();

        assertFalse(text.contains("SECRET-KEY-VALUE"));
        assertTrue(text.contains("***"));
    }

    @Test
    void rejectsInvalidSettings() {
        assertThrows(IllegalArgumentException.class, () -> new ReportConfig("k", " ", 30, false, 10));
        assertThrows(IllegalArgumentException.class, () -> new ReportConfig("k", "m", 0, false, 10));
        assertThrows(IllegalArgumentException.class, () -> new ReportConfig("k", "m", 30, false, 0));
    }
}
