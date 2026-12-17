package com.proctor.calibration;

import com.proctor.pose.HeadPose;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collects head poses while the candidate looks at the screen and turns them into a Baseline.
 * The baseline is the median, which ignores a stray frame. If the head moved too much, or too few
 * samples arrived, no baseline is produced and the caller should try again. Pure Java.
 */
public class PoseCalibrator {

    public enum Status {
        OK,
        TOO_FEW_SAMPLES,
        TOO_MUCH_MOVEMENT
    }

    /** baseline is null unless status is OK. */
    public record Result(Status status, Baseline baseline, double yawSpread, double pitchSpread) {
    }

    private final int minSamples;
    private final double maxSpreadDegrees;
    private final List<Double> yaws = new ArrayList<>();
    private final List<Double> pitches = new ArrayList<>();

    public PoseCalibrator(int minSamples, double maxSpreadDegrees) {
        this.minSamples = minSamples;
        this.maxSpreadDegrees = maxSpreadDegrees;
    }

    public void add(HeadPose pose) {
        yaws.add(pose.yaw());
        pitches.add(pose.pitch());
    }

    public int sampleCount() {
        return yaws.size();
    }

    public void reset() {
        yaws.clear();
        pitches.clear();
    }

    public Result finish() {
        if (yaws.size() < minSamples) {
            return new Result(Status.TOO_FEW_SAMPLES, null, 0, 0);
        }
        double yawSpread = standardDeviation(yaws);
        double pitchSpread = standardDeviation(pitches);
        if (yawSpread > maxSpreadDegrees || pitchSpread > maxSpreadDegrees) {
            return new Result(Status.TOO_MUCH_MOVEMENT, null, yawSpread, pitchSpread);
        }
        return new Result(Status.OK, new Baseline(median(yaws), median(pitches)), yawSpread, pitchSpread);
    }

    static double median(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }

    static double standardDeviation(List<Double> values) {
        double mean = 0;
        for (double v : values) {
            mean += v;
        }
        mean /= values.size();
        double sum = 0;
        for (double v : values) {
            sum += (v - mean) * (v - mean);
        }
        return Math.sqrt(sum / values.size());
    }
}
