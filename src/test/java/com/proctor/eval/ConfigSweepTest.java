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

class ConfigSweepTest {

    private static FaceResult face(double yawDeg) {
        float noseX = (float) (130 + 0.44 * 60 * Math.tan(Math.toRadians(yawDeg)));
        Landmarks lm = new Landmarks(new Point(100, 100), new Point(160, 100), new Point(noseX, 130),
                new Point(115, 150), new Point(145, 150));
        return new FaceResult(100, 60, 100, 100, 0.95f, lm);
    }

    /** Calibration at yaw 0, then a 6 second turn of 30 degrees. */
    private static ClipData turnClip(List<GroundTruthEvent> truth) {
        List<TimedFaces> frames = new ArrayList<>();
        for (int sec = 0; sec < 30; sec++) {
            double yaw = (sec >= 12 && sec < 18) ? 30 : 0;
            for (int i = 0; i < 10; i++) {
                frames.add(new TimedFaces(sec * 1000L + i * 100L, List.of(face(yaw))));
            }
        }
        return new ClipData("turn", frames, truth);
    }

    @Test
    void combinationsCoverEverySetting() {
        List<RuleConfig> configs = ConfigSweep.combinations(RuleConfig.defaults(),
                new double[]{20, 25, 30}, new double[]{15, 20}, new long[]{1500, 2000});

        assertEquals(12, configs.size());
        assertEquals(20.0, configs.get(0).yawLimitDeg(), 1e-9);
        assertEquals(1500, configs.get(0).lookAwayGraceMs());
    }

    @Test
    void settingsAreRankedByTotalErrors() {
        // A 30 degree turn really happened and should be reported.
        ClipData clip = turnClip(List.of(new GroundTruthEvent(EventType.LOOKING_AWAY, 12_000, 18_000)));
        List<RuleConfig> configs = ConfigSweep.combinations(RuleConfig.defaults(),
                new double[]{20, 40}, new double[]{20}, new long[]{2000});

        List<ConfigSweep.Row> rows = ConfigSweep.run(List.of(clip), configs, CalibrationConfig.defaults(), 2000);

        assertEquals(2, rows.size());
        // yaw limit 20 catches the 30 degree turn; yaw limit 40 does not.
        assertEquals(20.0, rows.get(0).config().yawLimitDeg(), 1e-9);
        assertEquals(0, rows.get(0).report().totalErrors());
        assertEquals(1, rows.get(1).report().totalErrors());
        assertTrue(rows.get(1).report().totalMissed() == 1);
    }
}
