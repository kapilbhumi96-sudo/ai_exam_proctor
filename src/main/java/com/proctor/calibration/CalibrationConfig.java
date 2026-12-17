package com.proctor.calibration;

/**
 * Settings for the calibration step at the start of a session.
 *
 * @param durationMillis    how long the candidate looks at the centre of the screen
 * @param minSamples        pose samples needed (a face must be visible for enough of the time)
 * @param maxSpreadDegrees  the head must stay this still (standard deviation of yaw and pitch)
 * @param maxAttempts       tries before giving up and using no correction
 */
public record CalibrationConfig(long durationMillis, int minSamples, double maxSpreadDegrees, int maxAttempts) {

    public CalibrationConfig {
        if (durationMillis <= 0 || minSamples < 1 || maxSpreadDegrees <= 0 || maxAttempts < 1) {
            throw new IllegalArgumentException("invalid calibration settings");
        }
    }

    public static CalibrationConfig defaults() {
        return new CalibrationConfig(5000, 30, 8.0, 3);
    }
}
