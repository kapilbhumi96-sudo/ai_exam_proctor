package com.proctor.risk;

import com.proctor.rules.EventType;

/**
 * How many risk points each kind of event is worth, and where the Low / Moderate / High levels begin.
 *
 * An event is worth: basePoints + pointsPerSecond * durationSeconds, capped at maxPoints, so one very
 * long event cannot hide everything else. The session score is the sum over all events.
 */
public record RiskConfig(Weight noFace, Weight multipleFaces, Weight lookingAway,
                         double moderateAt, double highAt) {

    /** Points for one kind of event. */
    public record Weight(double basePoints, double pointsPerSecond, double maxPoints) {
        public Weight {
            if (basePoints < 0 || pointsPerSecond < 0 || maxPoints <= 0) {
                throw new IllegalArgumentException("weights must be >= 0 and maxPoints > 0");
            }
        }
    }

    public RiskConfig {
        if (moderateAt <= 0 || highAt <= moderateAt) {
            throw new IllegalArgumentException("need 0 < moderateAt < highAt");
        }
    }

    /** Starting values. Tune them in docs/week-5-guide.md, step 5. */
    public static RiskConfig defaults() {
        return new RiskConfig(
                new Weight(5, 0.5, 20),     // NO_FACE
                new Weight(10, 1.0, 30),    // MULTIPLE_FACES: the strongest signal
                new Weight(2, 0.3, 10),     // LOOKING_AWAY: common in honest candidates, so cheap
                15, 40);
    }

    public Weight weightFor(EventType type) {
        return switch (type) {
            case NO_FACE -> noFace;
            case MULTIPLE_FACES -> multipleFaces;
            case LOOKING_AWAY -> lookingAway;
        };
    }

    /** Risk points for one event of the given type and duration. */
    public double points(EventType type, long durationMillis) {
        Weight w = weightFor(type);
        double seconds = Math.max(0, durationMillis) / 1000.0;
        return Math.min(w.maxPoints(), w.basePoints() + w.pointsPerSecond() * seconds);
    }

    public RiskLevel levelFor(double score) {
        if (score >= highAt) {
            return RiskLevel.HIGH;
        }
        if (score >= moderateAt) {
            return RiskLevel.MODERATE;
        }
        return RiskLevel.LOW;
    }
}
