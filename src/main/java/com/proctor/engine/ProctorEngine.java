package com.proctor.engine;

import com.proctor.calibration.Baseline;
import com.proctor.calibration.CalibrationConfig;
import com.proctor.calibration.PoseCalibrator;
import com.proctor.detection.FaceResult;
import com.proctor.pose.HeadPose;
import com.proctor.pose.HeadPoseEstimator;
import com.proctor.pose.PoseSmoother;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;
import com.proctor.rules.RuleEngine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The whole decision pipeline after face detection, in pure Java: pick the main face, estimate and smooth
 * its head pose, run the calibration step, apply the baseline, and feed the rule engine.
 *
 * The live app and the replay tool both use this class, so tuning results from recorded clips carry over
 * to the real thing. It never reads a clock: every call gets the frame's timestamp.
 *
 * Phases: it starts in CALIBRATING (the candidate looks at the screen centre, no events are reported),
 * then switches to RUNNING.
 */
public class ProctorEngine {

    /** Smoothing used by the live app and the replay tool, so both behave the same. */
    public static final double DEFAULT_SMOOTHING = 0.4;

    public enum Stage {
        CALIBRATING,
        RUNNING
    }

    /**
     * Everything the caller needs after one frame.
     *
     * @param calibrationProgress 0..1 while calibrating
     * @param banner              text to show on the video while calibrating
     * @param message             a one-off message (for the log) when something happened this frame
     * @param pose                head pose of the main face: relative to the baseline when RUNNING,
     *                            as measured while CALIBRATING
     * @param updates             events that started or ended on this frame
     */
    public record Output(Stage stage, double calibrationProgress, Optional<String> banner,
                         Optional<String> message, List<FaceResult> faces, Optional<FaceResult> mainFace,
                         Optional<HeadPose> pose, List<EventUpdate> updates,
                         EnumSet<EventType> active, EnumMap<EventType, Long> activeStarts) {
    }

    private final RuleConfig ruleConfig;
    private final CalibrationConfig calibrationConfig;
    private final PoseSmoother smoother;
    private final PoseCalibrator calibrator;
    private final AtomicBoolean recalibrationRequested = new AtomicBoolean(false);

    private RuleEngine rules;
    private Stage stage = Stage.CALIBRATING;
    private long calibrationStart = -1;
    private int failedAttempts;
    private boolean calibrated;
    private Baseline baseline = Baseline.ZERO;

    public ProctorEngine(RuleConfig ruleConfig, CalibrationConfig calibrationConfig, double smoothingAlpha) {
        this.ruleConfig = ruleConfig;
        this.calibrationConfig = calibrationConfig;
        this.smoother = new PoseSmoother(smoothingAlpha);
        this.calibrator = new PoseCalibrator(calibrationConfig.minSamples(), calibrationConfig.maxSpreadDegrees());
        this.rules = new RuleEngine(ruleConfig);
    }

    /** Asks for a new calibration. Safe to call from any thread; it takes effect on the next frame. */
    public void requestRecalibration() {
        recalibrationRequested.set(true);
    }

    public Stage stage() {
        return stage;
    }

    /** The baseline in use, if calibration succeeded. */
    public Optional<Baseline> baseline() {
        return calibrated ? Optional.of(baseline) : Optional.empty();
    }

    /** Processes one frame. Call with increasing timestamps. */
    public Output process(List<FaceResult> faces, long nowMillis) {
        List<EventUpdate> updates = new ArrayList<>();
        String message = null;

        if (recalibrationRequested.getAndSet(false)) {
            updates.addAll(rules.flush(nowMillis));      // close open events: the situation is being reset
            rules = new RuleEngine(ruleConfig);
            stage = Stage.CALIBRATING;
            calibrator.reset();
            calibrationStart = -1;
            failedAttempts = 0;
            calibrated = false;
            baseline = Baseline.ZERO;
            smoother.reset();
            message = "Recalibrating: look at the centre of the screen";
        }

        Optional<FaceResult> main = faces.stream()
                .filter(FaceResult::hasLandmarks)
                .max(Comparator.comparingInt(FaceResult::area));
        Optional<HeadPose> smoothed = Optional.empty();
        if (main.isPresent()) {
            Optional<HeadPose> raw = HeadPoseEstimator.estimate(main.get().landmarks());
            if (raw.isPresent()) {
                smoothed = Optional.of(smoother.update(raw.get()));
            }
        } else {
            smoother.reset();
        }

        double progress = 0;
        Optional<String> banner = Optional.empty();

        if (stage == Stage.CALIBRATING) {
            if (calibrationStart < 0) {
                calibrationStart = nowMillis;
            }
            smoothed.ifPresent(calibrator::add);

            long elapsed = nowMillis - calibrationStart;
            if (elapsed >= calibrationConfig.durationMillis()) {
                message = finishCalibration(nowMillis);
                elapsed = nowMillis - calibrationStart;
            }
            if (stage == Stage.CALIBRATING) {
                long remainingMs = Math.max(0, calibrationConfig.durationMillis() - elapsed);
                progress = Math.min(1.0, elapsed / (double) calibrationConfig.durationMillis());
                banner = Optional.of(String.format(Locale.ROOT,
                        "CALIBRATING: look at the centre of the screen (%d s)", (remainingMs + 999) / 1000));
            }
        }

        Optional<HeadPose> poseOut = smoothed;
        if (stage == Stage.RUNNING) {
            poseOut = smoothed.map(baseline::apply);
            updates.addAll(rules.update(nowMillis, faces.size(), poseOut));
            progress = 1.0;
        }

        return new Output(stage, progress, banner, Optional.ofNullable(message), faces, main, poseOut,
                updates, rules.activeTypes(), rules.activeStarts());
    }

    /** Ends every open event. Call when the session or the clip is over. */
    public List<EventUpdate> flush(long nowMillis) {
        return rules.flush(nowMillis);
    }

    private String finishCalibration(long nowMillis) {
        PoseCalibrator.Result result = calibrator.finish();
        if (result.status() == PoseCalibrator.Status.OK) {
            baseline = result.baseline();
            calibrated = true;
            stage = Stage.RUNNING;
            return String.format(Locale.ROOT, "Calibrated: baseline yaw %+.0f, pitch %+.0f",
                    baseline.yaw(), baseline.pitch());
        }

        failedAttempts++;
        String reason = result.status() == PoseCalibrator.Status.TOO_FEW_SAMPLES
                ? "face not visible enough" : "head moved too much";
        if (failedAttempts >= calibrationConfig.maxAttempts()) {
            baseline = Baseline.ZERO;
            calibrated = false;
            stage = Stage.RUNNING;
            return "Calibration failed (" + reason + "): using default angles";
        }
        calibrator.reset();
        calibrationStart = nowMillis;
        return "Calibration failed (" + reason + "), trying again";
    }
}
