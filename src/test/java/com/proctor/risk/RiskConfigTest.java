package com.proctor.risk;

import com.proctor.rules.EventType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RiskConfigTest {

    private final RiskConfig config = RiskConfig.defaults();

    @Test
    void eventPointsGrowWithDuration() {
        // LOOKING_AWAY: 2 base + 0.3 per second, 10 seconds -> 5
        assertEquals(5.0, config.points(EventType.LOOKING_AWAY, 10_000), 1e-9);
    }

    @Test
    void eventPointsAreCapped() {
        // NO_FACE: 5 + 0.5 * 100 = 55, capped at 20
        assertEquals(20.0, config.points(EventType.NO_FACE, 100_000), 1e-9);
    }

    @Test
    void levelsBeginAtTheirThresholds() {
        assertEquals(RiskLevel.LOW, config.levelFor(0));
        assertEquals(RiskLevel.LOW, config.levelFor(14.9));
        assertEquals(RiskLevel.MODERATE, config.levelFor(15));
        assertEquals(RiskLevel.MODERATE, config.levelFor(39.9));
        assertEquals(RiskLevel.HIGH, config.levelFor(40));
    }

    @Test
    void rejectsInvalidWeights() {
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig.Weight(-1, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig.Weight(1, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig.Weight(1, 1, 0));
    }

    @Test
    void rejectsInvalidThresholds() {
        RiskConfig.Weight w = new RiskConfig.Weight(1, 1, 10);
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig(w, w, w, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig(w, w, w, 20, 20));
    }
}
