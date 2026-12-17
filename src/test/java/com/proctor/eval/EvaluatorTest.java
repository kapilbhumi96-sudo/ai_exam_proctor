package com.proctor.eval;

import com.proctor.eval.EvaluationReport.TypeStats;
import com.proctor.rules.EventType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvaluatorTest {

    private static final long TOLERANCE = 2000;

    private static GroundTruthEvent real(EventType t, long startSec, long endSec) {
        return new GroundTruthEvent(t, startSec * 1000, endSec * 1000);
    }

    private static DetectedEvent seen(EventType t, long startSec, long endSec, long alertSec) {
        return new DetectedEvent(t, startSec * 1000, endSec * 1000, alertSec * 1000);
    }

    @Test
    void anOverlappingReportOfTheSameTypeCountsAsCaught() {
        EvaluationReport r = Evaluator.evaluate(
                List.of(real(EventType.LOOKING_AWAY, 10, 20)),
                List.of(seen(EventType.LOOKING_AWAY, 10, 19, 12)), TOLERANCE);

        TypeStats s = r.statsOf(EventType.LOOKING_AWAY);
        assertEquals(1, s.truth());
        assertEquals(1, s.caught());
        assertEquals(0, s.missed());
        assertEquals(0, s.falseAlarms());
        assertEquals(2.0, s.meanDelaySeconds(), 1e-9);
        assertEquals(1.0, s.detectionRate(), 1e-9);
    }

    @Test
    void aRealEventWithNoReportIsMissed() {
        EvaluationReport r = Evaluator.evaluate(List.of(real(EventType.NO_FACE, 10, 20)), List.of(), TOLERANCE);

        assertEquals(1, r.statsOf(EventType.NO_FACE).missed());
        assertEquals(0.0, r.statsOf(EventType.NO_FACE).detectionRate(), 1e-9);
        assertTrue(Double.isNaN(r.statsOf(EventType.NO_FACE).meanDelaySeconds()));
    }

    @Test
    void aReportThatMatchesNothingIsAFalseAlarm() {
        EvaluationReport r = Evaluator.evaluate(List.of(),
                List.of(seen(EventType.LOOKING_AWAY, 30, 35, 32)), TOLERANCE);

        assertEquals(1, r.statsOf(EventType.LOOKING_AWAY).falseAlarms());
        assertEquals(1, r.totalErrors());
        assertTrue(Double.isNaN(r.statsOf(EventType.LOOKING_AWAY).detectionRate()));
    }

    @Test
    void theTypeMustMatch() {
        EvaluationReport r = Evaluator.evaluate(
                List.of(real(EventType.NO_FACE, 10, 20)),
                List.of(seen(EventType.LOOKING_AWAY, 10, 20, 12)), TOLERANCE);

        assertEquals(1, r.statsOf(EventType.NO_FACE).missed());
        assertEquals(1, r.statsOf(EventType.LOOKING_AWAY).falseAlarms());
    }

    @Test
    void theToleranceAllowsSlightlyEarlyOrLateReports() {
        // The report ends 1.5 s before the real event starts: inside the 2 s tolerance.
        EvaluationReport near = Evaluator.evaluate(
                List.of(real(EventType.NO_FACE, 20, 30)),
                List.of(new DetectedEvent(EventType.NO_FACE, 10_000, 18_500, 13_000)), TOLERANCE);
        // 5 s before: too far.
        EvaluationReport far = Evaluator.evaluate(
                List.of(real(EventType.NO_FACE, 20, 30)),
                List.of(new DetectedEvent(EventType.NO_FACE, 10_000, 15_000, 13_000)), TOLERANCE);

        assertEquals(1, near.statsOf(EventType.NO_FACE).caught());
        assertEquals(0, far.statsOf(EventType.NO_FACE).caught());
    }

    @Test
    void oneReportCannotCatchTwoRealEvents() {
        EvaluationReport r = Evaluator.evaluate(
                List.of(real(EventType.LOOKING_AWAY, 10, 12), real(EventType.LOOKING_AWAY, 13, 15)),
                List.of(seen(EventType.LOOKING_AWAY, 10, 15, 12)), TOLERANCE);

        TypeStats s = r.statsOf(EventType.LOOKING_AWAY);
        assertEquals(2, s.truth());
        assertEquals(1, s.caught());
        assertEquals(1, s.missed());
        assertEquals(0, s.falseAlarms());
    }

    @Test
    void reportsMergeAndComputeFalseAlarmsPerTenMinutes() {
        EvaluationReport a = Evaluator.evaluate(List.of(), List.of(seen(EventType.NO_FACE, 5, 9, 8)), TOLERANCE)
                .withVideoMillis(300_000);
        EvaluationReport b = Evaluator.evaluate(List.of(real(EventType.NO_FACE, 5, 9)), List.of(), TOLERANCE)
                .withVideoMillis(300_000);

        EvaluationReport total = a.merge(b);

        assertEquals(600_000, total.videoMillis());
        assertEquals(1, total.totalFalseAlarms());
        assertEquals(1, total.totalMissed());
        assertEquals(2, total.totalErrors());
        assertEquals(1.0, total.falseAlarmsPer10Min(), 1e-9);
        assertTrue(total.toTable().contains("TOTAL"));
    }
}
