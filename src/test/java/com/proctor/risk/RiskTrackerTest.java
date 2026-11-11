package com.proctor.risk;

import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RiskTrackerTest {

    private final RiskTracker tracker = new RiskTracker(RiskConfig.defaults());

    private static EventUpdate ended(EventType type, long startMs, long endMs) {
        return new EventUpdate(EventUpdate.Kind.ENDED, type, startMs, endMs, "");
    }

    @Test
    void anEmptySessionIsLowRisk() {
        RiskResult result = tracker.snapshot(Map.of(), 0);

        assertEquals(0.0, result.score(), 1e-9);
        assertEquals(RiskLevel.LOW, result.level());
        assertEquals(0, result.totalEvents());
    }

    @Test
    void anEndedEventAddsPointsCountAndDuration() {
        tracker.recordEnded(ended(EventType.LOOKING_AWAY, 0, 10_000));

        RiskResult result = tracker.snapshot(Map.of(), 20_000);

        assertEquals(5.0, result.score(), 1e-9);
        assertEquals(1, result.countOf(EventType.LOOKING_AWAY));
        assertEquals(10_000, result.durationOf(EventType.LOOKING_AWAY));
        assertEquals(0, result.countOf(EventType.NO_FACE));
    }

    @Test
    void aRunningEventCountsInTheSnapshotButNotInTheTotals() {
        // MULTIPLE_FACES running for 5 s: 10 + 1.0 * 5 = 15 -> MODERATE
        RiskResult result = tracker.snapshot(Map.of(EventType.MULTIPLE_FACES, 1_000L), 6_000);

        assertEquals(15.0, result.score(), 1e-9);
        assertEquals(RiskLevel.MODERATE, result.level());
        assertEquals(1, result.countOf(EventType.MULTIPLE_FACES));

        RiskResult later = tracker.snapshot(Map.of(), 6_000);
        assertEquals(0.0, later.score(), 1e-9);
    }

    @Test
    void severalLongEventsReachHighRisk() {
        tracker.recordEnded(ended(EventType.MULTIPLE_FACES, 0, 60_000));        // capped at 30
        tracker.recordEnded(ended(EventType.MULTIPLE_FACES, 100_000, 160_000)); // capped at 30

        RiskResult result = tracker.snapshot(Map.of(), 200_000);

        assertEquals(60.0, result.score(), 1e-9);
        assertEquals(RiskLevel.HIGH, result.level());
        assertEquals(2, result.countOf(EventType.MULTIPLE_FACES));
    }

    @Test
    void typesAreTrackedSeparately() {
        tracker.recordEnded(ended(EventType.NO_FACE, 0, 4_000));          // 5 + 2 = 7
        tracker.recordEnded(ended(EventType.LOOKING_AWAY, 5_000, 7_000)); // 2 + 0.6 = 2.6

        RiskResult result = tracker.snapshot(Map.of(), 10_000);

        assertEquals(9.6, result.score(), 1e-9);
        assertEquals(2, result.totalEvents());
        assertEquals(4_000, result.durationOf(EventType.NO_FACE));
        assertEquals(2_000, result.durationOf(EventType.LOOKING_AWAY));
    }

    @Test
    void rejectsUpdatesThatHaveNotEnded() {
        EventUpdate started = new EventUpdate(EventUpdate.Kind.STARTED, EventType.NO_FACE, 0, 3000, "");

        assertThrows(IllegalArgumentException.class, () -> tracker.recordEnded(started));
    }
}
