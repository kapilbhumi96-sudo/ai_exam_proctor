package com.proctor.report;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportRunnerTest {

    private static final ReportService RULES_ONLY = new ReportService(
            (input, config) -> {
                throw new ReportException("not used");
            }, new RuleBasedReportGenerator());

    @Test
    void writesTheHtmlFileForTheSession() throws Exception {
        Path dir = Files.createTempDirectory("proctor-reports");
        Path file = null;
        try {
            ReportRunner.Generated g = ReportRunner.generateAndSave(ReportTestData.storeWithSampleSession(), 1,
                    ReportTestData.config(null), dir.resolve("reports"), RULES_ONLY, 2_000_000_000_000L);
            file = g.file();

            assertEquals("session-1.html", file.getFileName().toString());
            assertTrue(Files.exists(file));
            String html = Files.readString(file);
            assertTrue(html.contains("Proctoring session report"));
            assertTrue(html.contains("LOOKING AWAY"));
            assertFalse(g.result().usedAi());
        } finally {
            if (file != null) {
                Files.deleteIfExists(file);
                Files.deleteIfExists(file.getParent());
            }
            Files.deleteIfExists(dir);
        }
    }

    @Test
    void anUnknownSessionIsReportedAndNoFileIsWritten() throws Exception {
        Path dir = Files.createTempDirectory("proctor-reports");
        try {
            assertThrows(ReportException.class, () -> ReportRunner.generateAndSave(ReportTestData.storeWithSampleSession(),
                    99, ReportTestData.config(null), dir.resolve("reports"), RULES_ONLY, 0L));
            assertFalse(Files.exists(dir.resolve("reports")));
        } finally {
            Files.deleteIfExists(dir);
        }
    }
}
