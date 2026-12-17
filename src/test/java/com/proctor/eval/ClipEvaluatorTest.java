package com.proctor.eval;

import com.proctor.calibration.CalibrationConfig;
import com.proctor.detection.FaceResult;
import com.proctor.detection.Landmarks;
import com.proctor.detection.Landmarks.Point;
import com.proctor.rules.EventType;
import com.proctor.rules.RuleConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipEvaluatorTest {

    private static final long TOLERANCE = 2000;

    private static FaceResult face(double yawDeg) {
        float noseX = (float) (130 + 0.44 * 60 * Math.tan(Math.toRadians(yawDeg)));
        Landmarks lm = new Landmarks(new Point(100, 100), new Point(160, 100), new Point(noseX, 130),
                new Point(115, 150), new Point(145, 150));
        return new FaceResult(100, 60, 100, 100, 0.95f, lm);
    }

    /** 30 s clip at 10 frames/s: yaw 0 for 5 s (calibration), then the given segments. */
    private static List<TimedFaces> clip(double[] yawBySecond) {
        List<TimedFaces> frames = new ArrayList<>();
        for (int sec = 0; sec < yawBySecond.length; sec++) {
            for (int i = 0; i < 10; i++) {
                double yaw = yawBySecond[sec];
                List<FaceResult> faces = Double.isNaN(yaw) ? List.of() : List.of(face(yaw));
                frames.add(new TimedFaces(sec * 1000L + i * 100L, faces));
            }
        }
        return frames;
    }

    private static double[] seconds(int total, int from, int to, double yaw) {
        double[] y = new double[total];
        for (int s = from; s < to; s++) {
            y[s] = yaw;
        }
        return y;
    }

    @Test
    void aRealLookAwayIsCaughtAndAHonestClipHasNoFalseAlarms() {
        double[] yaw = seconds(30, 12, 18, 45);      // looks away from 12 s to 18 s
        ClipData cheating = new ClipData("cheat", clip(yaw),
                List.of(new GroundTruthEvent(EventType.LOOKING_AWAY, 12_000, 18_000)));
        ClipData honest = new ClipData("honest", clip(new double[30]), List.of());

        EvaluationReport r1 = ClipEvaluator.evaluate(cheating, RuleConfig.defaults(), CalibrationConfig.defaults(), TOLERANCE);
        EvaluationReport r2 = ClipEvaluator.evaluate(honest, RuleConfig.defaults(), CalibrationConfig.defaults(), TOLERANCE);

        assertEquals(1, r1.statsOf(EventType.LOOKING_AWAY).caught());
        assertEquals(0, r1.totalFalseAlarms());
        assertTrue(r1.statsOf(EventType.LOOKING_AWAY).meanDelaySeconds() >= 1.5);
        assertEquals(0, r2.totalErrors());
        assertTrue(r1.videoMillis() > 25_000);
    }

    @Test
    void aShortGlanceBelowTheGracePeriodIsNotReported() {
        double[] yaw = seconds(30, 12, 13, 45);      // 1 second only
        ClipData glance = new ClipData("glance", clip(yaw), List.of());

        EvaluationReport r = ClipEvaluator.evaluate(glance, RuleConfig.defaults(), CalibrationConfig.defaults(), TOLERANCE);

        assertEquals(0, r.totalFalseAlarms());
    }

    @Test
    void leavingTheFrameIsCaughtAsNoFace() {
        double[] yaw = seconds(30, 12, 20, Double.NaN);
        ClipData away = new ClipData("gone", clip(yaw),
                List.of(new GroundTruthEvent(EventType.NO_FACE, 12_000, 20_000)));

        EvaluationReport r = ClipEvaluator.evaluate(away, RuleConfig.defaults(), CalibrationConfig.defaults(), TOLERANCE);

        assertEquals(1, r.statsOf(EventType.NO_FACE).caught());
        assertEquals(0, r.totalFalseAlarms());
    }
}
