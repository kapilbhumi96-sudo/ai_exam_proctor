package com.proctor.report;

import com.proctor.rules.EventType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptBuilderTest {

    @Test
    void theUserPromptContainsTheFactsOfTheSession() throws Exception {
        String prompt = PromptBuilder.userPrompt(ReportTestData.sampleInput(), ReportTestData.config("k"));

        assertTrue(prompt.contains("Session length: 04:12.0"));
        assertTrue(prompt.contains("Automatic risk level: LOW (score 12.6)"));
        assertTrue(prompt.contains("1. 00:12.4 LOOKING_AWAY 5.4 s (peak yaw 41, peak pitch 6)"));
        assertTrue(prompt.contains("2. 00:40.0 NO_FACE 8.0 s"));
        assertTrue(prompt.contains("NO_FACE: 1 event(s), 8.0 s in total"));
        assertTrue(prompt.contains("MULTIPLE_FACES: 0 event(s), 0.0 s in total"));
    }

    @Test
    void theThresholdsInThePromptComeFromTheConfiguration() throws Exception {
        String prompt = PromptBuilder.userPrompt(ReportTestData.sampleInput(), ReportTestData.config("k"));

        assertTrue(prompt.contains("more than 25 degrees sideways or 20 degrees up or down"));
        assertTrue(prompt.contains("LOW below 15, MODERATE from 15, HIGH from 40"));
    }

    @Test
    void theNameIsLeftOutUnlessTheConfigurationAllowsIt() throws Exception {
        ReportInput input = ReportTestData.sampleInput();

        String without = PromptBuilder.userPrompt(input, new ReportConfig("k", "m", 30, false, 60));
        String with = PromptBuilder.userPrompt(input, new ReportConfig("k", "m", 30, true, 60));

        assertFalse(without.contains("asha"));
        assertTrue(without.contains("Candidate: the candidate"));
        assertTrue(with.contains("Candidate: asha"));
    }

    @Test
    void tooManyEventsAreCutDownToTheLongestOnesInTimeOrder() throws Exception {
        ReportInput input = ReportTestData.input(ReportTestData.store(
                ReportTestData.ended(EventType.LOOKING_AWAY, 10_000, 11_000, ""),
                ReportTestData.ended(EventType.LOOKING_AWAY, 20_000, 29_000, ""),
                ReportTestData.ended(EventType.NO_FACE, 40_000, 46_000, ""),
                ReportTestData.ended(EventType.LOOKING_AWAY, 60_000, 61_500, "")));

        String prompt = PromptBuilder.userPrompt(input, new ReportConfig("k", "m", 30, false, 2));

        assertTrue(prompt.contains("only the 2 longest of 4 events are listed"));
        assertTrue(prompt.contains("1. 00:20.0 LOOKING_AWAY 9.0 s"));
        assertTrue(prompt.contains("2. 00:40.0 NO_FACE 6.0 s"));
        assertFalse(prompt.contains("00:10.0"));
    }

    @Test
    void theSystemPromptSetsTheRules() {
        String system = PromptBuilder.systemPrompt();

        assertTrue(system.contains("ONLY"));
        assertTrue(system.contains("Never say or imply that the candidate cheated"));
        assertTrue(system.contains("Summary, Key observations, Risk assessment, Suggested review steps, Limitations"));
        assertEquals(-1, system.indexOf("asha"));
    }
}
