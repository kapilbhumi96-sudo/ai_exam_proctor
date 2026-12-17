package com.proctor.report;

import com.proctor.rules.EventType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportRendererTest {

    private static final long NOW = 2_000_000_000_000L;

    private static ReportResult result(boolean ai) {
        return new ReportResult("## Summary\nAll fine.\n- point one", ai, ai ? "Written by AI" : "Written by rules");
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1)) {
            n++;
        }
        return n;
    }

    @Test
    void containsTheDisclaimerAndTheNote() throws Exception {
        String html = ReportRenderer.render(ReportTestData.sampleInput(), result(true), NOW);

        assertTrue(html.contains("not proof of misconduct"));
        assertTrue(html.contains("Written by AI"));
        assertTrue(html.startsWith("<!DOCTYPE html>"));
    }

    @Test
    void showsTheRiskLevelAndSessionDetails() throws Exception {
        String html = ReportRenderer.render(ReportTestData.highRiskInput(), result(false), NOW);

        assertTrue(html.contains("<span class=\"badge HIGH\">HIGH</span>"));
        assertTrue(html.contains("score 60.0"));
        assertTrue(html.contains("#1"));
        assertTrue(html.contains("asha"));
    }

    @Test
    void hasOneRowPerEventInTheLog() throws Exception {
        String html = ReportRenderer.render(ReportTestData.sampleInput(), result(false), NOW);

        assertTrue(html.contains("<td>00:12.4</td>"));
        assertTrue(html.contains("<td>00:40.0</td>"));
        // Each type appears once in the totals table, plus once per event in the log.
        assertEquals(2, count(html, "<td>LOOKING AWAY</td>"));
        assertEquals(2, count(html, "<td>NO FACE</td>"));
        assertEquals(1, count(html, "<td>MULTIPLE FACES</td>"));
    }

    @Test
    void textFromTheDatabaseAndFromTheModelIsEscaped() throws Exception {
        ReportInput input = ReportTestData.input(ReportTestData.store(
                ReportTestData.ended(EventType.NO_FACE, 5_000, 9_000, "<b>bold</b> & \"quotes\"")));
        ReportResult evil = new ReportResult("## <script>alert(1)</script>", true, "<i>note</i>");

        String html = ReportRenderer.render(input, evil, NOW);

        assertFalse(html.contains("<script>"));
        assertFalse(html.contains("<b>bold</b>"));
        assertFalse(html.contains("<i>note</i>"));
        assertTrue(html.contains("&lt;b&gt;bold&lt;/b&gt; &amp; &quot;quotes&quot;"));
    }

    @Test
    void aSessionWithoutEventsSaysSo() throws Exception {
        String html = ReportRenderer.render(ReportTestData.emptyInput(), result(false), NOW);

        assertTrue(html.contains("No events were recorded."));
    }
}
