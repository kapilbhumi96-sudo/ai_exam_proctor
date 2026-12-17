package com.proctor.report;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleBasedReportGeneratorTest {

    private final RuleBasedReportGenerator generator = new RuleBasedReportGenerator();

    @Test
    void hasAllFiveSections() throws Exception {
        String report = generator.generate(ReportTestData.sampleInput(), ReportTestData.config(null));

        for (String heading : new String[]{"## Summary", "## Key observations", "## Risk assessment",
                "## Suggested review steps", "## Limitations"}) {
            assertTrue(report.contains(heading), heading);
        }
    }

    @Test
    void listsEachEventTypeWithCountTotalAndLongest() throws Exception {
        String report = generator.generate(ReportTestData.sampleInput(), ReportTestData.config(null));

        assertTrue(report.contains("Looking away from the screen: 1 event(s), 5.4 s in total; the longest lasted 5.4 s, starting at 00:12.4."));
        assertTrue(report.contains("No face visible: 1 event(s), 8.0 s in total"));
        assertFalse(report.contains("More than one face visible"));
        assertTrue(report.contains("The session lasted 04:12.0"));
        assertTrue(report.contains("risk level is LOW (score 12.6)"));
    }

    @Test
    void aSessionWithoutEventsSaysSo() throws Exception {
        String report = generator.generate(ReportTestData.emptyInput(), ReportTestData.config(null));

        assertTrue(report.contains("No events were recorded."));
        assertTrue(report.contains("No follow-up is needed"));
    }

    @Test
    void theRiskWordingFollowsTheLevel() throws Exception {
        String high = generator.generate(ReportTestData.highRiskInput(), ReportTestData.config(null));
        String low = generator.generate(ReportTestData.sampleInput(), ReportTestData.config(null));

        assertTrue(high.contains("HIGH means a human should review this session before any decision is made."));
        assertTrue(low.contains("LOW means few or short events"));
    }

    @Test
    void theLimitationsAreHonestAboutWhatIsNotMonitored() throws Exception {
        String report = generator.generate(ReportTestData.sampleInput(), ReportTestData.config(null));

        assertTrue(report.contains("Objects such as phones"));
        assertTrue(report.contains("No video is stored"));
        assertTrue(report.contains("not proof of misconduct"));
    }
}
