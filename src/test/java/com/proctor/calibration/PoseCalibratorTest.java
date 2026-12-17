package com.proctor.calibration;

import com.proctor.pose.HeadPose;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PoseCalibratorTest {

    @Test
    void baselineIsTheMedianOfTheSamples() {
        PoseCalibrator c = new PoseCalibrator(5, 8.0);
        for (double yaw : new double[]{10, 12, 11, 9, 13}) {
            c.add(new HeadPose(yaw, -4, 0));
        }

        PoseCalibrator.Result result = c.finish();

        assertEquals(PoseCalibrator.Status.OK, result.status());
        assertEquals(11.0, result.baseline().yaw(), 1e-9);
        assertEquals(-4.0, result.baseline().pitch(), 1e-9);
    }

    @Test
    void aStrayFrameDoesNotMoveTheMedian() {
        PoseCalibrator c = new PoseCalibrator(5, 20.0);
        for (double yaw : new double[]{10, 10, 10, 10, 10, 10, 10, 10, 10, 40}) {
            c.add(new HeadPose(yaw, 0, 0));
        }

        assertEquals(10.0, c.finish().baseline().yaw(), 1e-9);
    }

    @Test
    void tooFewSamplesGiveNoBaseline() {
        PoseCalibrator c = new PoseCalibrator(30, 8.0);
        c.add(new HeadPose(0, 0, 0));

        PoseCalibrator.Result result = c.finish();

        assertEquals(PoseCalibrator.Status.TOO_FEW_SAMPLES, result.status());
        assertEquals(null, result.baseline());
    }

    @Test
    void movingTheHeadTooMuchGivesNoBaseline() {
        PoseCalibrator c = new PoseCalibrator(4, 8.0);
        for (double yaw : new double[]{-30, 30, -30, 30}) {
            c.add(new HeadPose(yaw, 0, 0));
        }

        PoseCalibrator.Result result = c.finish();

        assertEquals(PoseCalibrator.Status.TOO_MUCH_MOVEMENT, result.status());
        assertTrue(result.yawSpread() > 8.0);
    }

    @Test
    void resetForgetsCollectedSamples() {
        PoseCalibrator c = new PoseCalibrator(1, 8.0);
        c.add(new HeadPose(5, 5, 0));

        c.reset();

        assertEquals(0, c.sampleCount());
    }

    @Test
    void baselineSubtractsYawAndPitchAndKeepsRoll() {
        HeadPose relative = new Baseline(10, -4).apply(new HeadPose(25, 6, 3));

        assertEquals(15.0, relative.yaw(), 1e-9);
        assertEquals(10.0, relative.pitch(), 1e-9);
        assertEquals(3.0, relative.roll(), 1e-9);
    }
}
