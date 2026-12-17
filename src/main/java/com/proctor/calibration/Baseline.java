package com.proctor.calibration;

import com.proctor.pose.HeadPose;

/**
 * The candidate's normal head position while looking at the centre of the screen.
 * Subtracting it from every later pose makes "looking away" mean "away from the candidate's own normal".
 */
public record Baseline(double yaw, double pitch) {

    /** No correction at all. */
    public static final Baseline ZERO = new Baseline(0, 0);

    /** Returns the pose relative to this baseline. Roll is kept as measured. */
    public HeadPose apply(HeadPose pose) {
        return new HeadPose(pose.yaw() - yaw, pose.pitch() - pitch, pose.roll());
    }
}
