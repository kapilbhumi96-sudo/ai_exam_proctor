package com.proctor.engine;

import com.proctor.calibration.CalibrationConfig;
import com.proctor.detection.FaceResult;
import com.proctor.detection.Landmarks;
import com.proctor.detection.Landmarks.Point;
import com.proctor.engine.ProctorEngine.Output;
import com.proctor.engine.ProctorEngine.Stage;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProctorEngineTest {

    private static final int STEP_MS = 100;

    private final ProctorEngine engine =
            new ProctorEngine(RuleConfig.defaults(), CalibrationConfig.defaults(), 1.0);

    /** A face whose landmarks give (about) the requested yaw and pitch. Eye distance 60. */
    private static FaceResult face(double yawDeg, double pitchDeg, int size) {
        double protrusion = 0.44 * 60;
        float noseX = (float) (130 + protrusion * Math.tan(Math.toRadians(yawDeg)));
        float noseY = (float) (130 + protrusion * Math.tan(Math.toRadians(pitchDeg)));
        Landmarks lm = new Landmarks(new Point(100, 100), new Point(160, 100), new Point(noseX, noseY),
                new Point(115, 150), new Point(145, 150));
        return new FaceResult(100, 60, size, size, 0.95f, lm);
    }

    private static FaceResult face(double yawDeg, double pitchDeg) {
        return face(yawDeg, pitchDeg, 100);
    }

    private final List<EventUpdate> allUpdates = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private Output last;

    /** One frame every 100 ms from fromMs to toMs (inclusive), with the same faces each time. */
    private void feed(long fromMs, long toMs, List<FaceResult> faces) {
        for (long t = fromMs; t <= toMs; t += STEP_MS) {
            last = engine.process(faces, t);
            allUpdates.addAll(last.updates());
            last.message().ifPresent(messages::add);
        }
    }

    @Test
    void startsInCalibrationAndSwitchesToRunningAfterTheDuration() {
        feed(0, 4900, List.of(face(0, 0)));
        assertEquals(Stage.CALIBRATING, last.stage());
        assertTrue(last.banner().isPresent());

        feed(5000, 5000, List.of(face(0, 0)));

        assertEquals(Stage.RUNNING, last.stage());
        assertTrue(last.message().orElse("").contains("Calibrated"));
        assertTrue(engine.baseline().isPresent());
    }

    @Test
    void noEventsAreReportedWhileCalibrating() {
        feed(0, 4900, List.of());

        assertTrue(allUpdates.isEmpty());
    }

    @Test
    void theBaselineRemovesTheCandidatesNaturalHeadOffset() {
        // The candidate's screen is off to the side: their normal yaw is +15.
        feed(0, 5000, List.of(face(15, 0)));
        feed(5100, 15_000, List.of(face(15, 0)));
        assertTrue(allUpdates.isEmpty());
        assertEquals(0.0, last.pose().orElseThrow().yaw(), 1.0);

        // Now they turn 40 degrees further: relative yaw 40 > 25 limit.
        feed(15_100, 17_300, List.of(face(55, 0)));

        assertEquals(1, allUpdates.size());
        assertEquals(EventType.LOOKING_AWAY, allUpdates.get(0).type());
        assertEquals(EventUpdate.Kind.STARTED, allUpdates.get(0).kind());
    }

    @Test
    void calibrationRetriesWhenTheHeadMovesTooMuch() {
        // Yaw alternates between -30 and +30 every frame.
        for (long t = 0; t <= 5000; t += STEP_MS) {
            last = engine.process(List.of(face((t / STEP_MS) % 2 == 0 ? -30 : 30, 0)), t);
            last.message().ifPresent(messages::add);
        }

        assertEquals(Stage.CALIBRATING, last.stage());
        assertTrue(messages.get(messages.size() - 1).contains("trying again"));
        assertFalse(engine.baseline().isPresent());

        // Holding still for the next 5 seconds works.
        feed(5100, 10_100, List.of(face(0, 0)));
        assertEquals(Stage.RUNNING, last.stage());
        assertTrue(engine.baseline().isPresent());
    }

    @Test
    void calibrationGivesUpAfterTheMaximumAttemptsAndUsesNoCorrection() {
        ProctorEngine strict = new ProctorEngine(RuleConfig.defaults(),
                new CalibrationConfig(5000, 30, 8.0, 2), 1.0);
        Output out = null;
        String lastMessage = "";
        for (long t = 0; t <= 10_000; t += STEP_MS) {
            out = strict.process(List.of(face((t / STEP_MS) % 2 == 0 ? -30 : 30, 0)), t);
            if (out.message().isPresent()) {
                lastMessage = out.message().get();
            }
        }

        assertEquals(Stage.RUNNING, out.stage());
        assertTrue(lastMessage.contains("failed"));
        assertFalse(strict.baseline().isPresent());
    }

    @Test
    void noFaceDuringCalibrationMeansTryAgain() {
        feed(0, 5000, List.of());

        assertEquals(Stage.CALIBRATING, last.stage());
        assertTrue(messages.get(messages.size() - 1).contains("face not visible"));
    }

    @Test
    void recalibrationEndsOpenEventsAndRestartsCalibration() {
        feed(0, 5000, List.of(face(0, 0)));
        feed(5100, 8_100, List.of());                       // no face for 3 s: NO_FACE starts
        assertEquals(1, allUpdates.size());

        engine.requestRecalibration();
        last = engine.process(List.of(face(0, 0)), 8_200);
        allUpdates.addAll(last.updates());

        assertEquals(Stage.CALIBRATING, last.stage());
        assertEquals(2, allUpdates.size());
        assertEquals(EventUpdate.Kind.ENDED, allUpdates.get(1).kind());
        assertEquals(EventType.NO_FACE, allUpdates.get(1).type());
    }

    @Test
    void theMainFaceIsTheLargestOne() {
        feed(0, 5000, List.of(face(0, 0)));

        last = engine.process(List.of(face(0, 0, 60), face(0, 0, 140)), 5100);

        assertEquals(140, last.mainFace().orElseThrow().width());
    }

    @Test
    void facesWithoutLandmarksGiveNoPose() {
        feed(0, 5000, List.of(face(0, 0)));

        last = engine.process(List.of(new FaceResult(10, 10, 80, 80, 0.9f)), 5100);

        assertTrue(last.mainFace().isEmpty());
        assertTrue(last.pose().isEmpty());
    }
}
