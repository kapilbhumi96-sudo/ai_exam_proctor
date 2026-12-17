package com.proctor.report;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceTest {

    private static final class FakeAi implements ReportGenerator {
        int calls;
        final String answer;
        final String failure;

        FakeAi(String answer, String failure) {
            this.answer = answer;
            this.failure = failure;
        }

        @Override
        public String generate(ReportInput input, ReportConfig config) throws ReportException {
            calls++;
            if (failure != null) {
                throw new ReportException(failure);
            }
            return answer;
        }
    }

    private static ReportService service(FakeAi ai) {
        return new ReportService(ai, new RuleBasedReportGenerator());
    }

    @Test
    void usesTheAiWhenThereAreEventsAndAKey() throws Exception {
        FakeAi ai = new FakeAi("## Summary\nAI text", null);

        ReportResult r = service(ai).generate(ReportTestData.sampleInput(), ReportTestData.config("key"));

        assertTrue(r.usedAi());
        assertEquals("## Summary\nAI text", r.narrative());
        assertTrue(r.note().contains("gemini-test"));
        assertEquals(1, ai.calls);
    }

    @Test
    void withoutAKeyTheRulesWriteTheReport() throws Exception {
        FakeAi ai = new FakeAi("x", null);

        ReportResult r = service(ai).generate(ReportTestData.sampleInput(), ReportTestData.config(null));

        assertFalse(r.usedAi());
        assertEquals(0, ai.calls);
        assertTrue(r.note().contains("GEMINI_API_KEY"));
        assertTrue(r.narrative().contains("## Summary"));
    }

    @Test
    void aSessionWithoutEventsNeverCallsTheAi() throws Exception {
        FakeAi ai = new FakeAi("x", null);

        ReportResult r = service(ai).generate(ReportTestData.emptyInput(), ReportTestData.config("key"));

        assertFalse(r.usedAi());
        assertEquals(0, ai.calls);
        assertTrue(r.narrative().contains("No events were recorded."));
    }

    @Test
    void ifTheAiFailsTheRulesTakeOverAndTheNoteSaysWhy() throws Exception {
        FakeAi ai = new FakeAi(null, "HTTP 429: quota exceeded");

        ReportResult r = service(ai).generate(ReportTestData.sampleInput(), ReportTestData.config("key"));

        assertFalse(r.usedAi());
        assertEquals(1, ai.calls);
        assertTrue(r.note().contains("HTTP 429: quota exceeded"));
        assertTrue(r.narrative().contains("## Limitations"));
    }

    @Test
    void theFallbackReportIsComplete() throws Exception {
        FakeAi ai = new FakeAi(null, "boom");

        ReportResult r = service(ai).generate(ReportTestData.highRiskInput(), ReportTestData.config("key"));

        assertTrue(r.narrative().contains("HIGH"));
        assertTrue(r.narrative().contains("## Suggested review steps"));
    }
}
