package com.proctor.eval;

import com.proctor.rules.EventType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** How well the app's events matched what really happened. Immutable. */
public final class EvaluationReport {

    /**
     * Results for one event type.
     *
     * @param truth             real events in the labels
     * @param caught            real events the app reported
     * @param falseAlarms       events the app reported that did not really happen
     * @param totalDelayMillis  sum over caught events of (alert time - real start)
     */
    public record TypeStats(int truth, int caught, int falseAlarms, long totalDelayMillis) {

        public int missed() {
            return truth - caught;
        }

        /** Share of real events that were caught, or NaN if there were none. */
        public double detectionRate() {
            return truth == 0 ? Double.NaN : caught / (double) truth;
        }

        /** Average seconds from the real start to the alert, or NaN if nothing was caught. */
        public double meanDelaySeconds() {
            return caught == 0 ? Double.NaN : totalDelayMillis / 1000.0 / caught;
        }

        TypeStats plus(TypeStats o) {
            return new TypeStats(truth + o.truth, caught + o.caught, falseAlarms + o.falseAlarms,
                    totalDelayMillis + o.totalDelayMillis);
        }
    }

    private static final TypeStats NONE = new TypeStats(0, 0, 0, 0);

    private final Map<EventType, TypeStats> stats;
    private final long videoMillis;

    public EvaluationReport(Map<EventType, TypeStats> stats, long videoMillis) {
        EnumMap<EventType, TypeStats> copy = new EnumMap<>(EventType.class);
        copy.putAll(stats);
        this.stats = Collections.unmodifiableMap(copy);
        this.videoMillis = videoMillis;
    }

    public TypeStats statsOf(EventType type) {
        return stats.getOrDefault(type, NONE);
    }

    public long videoMillis() {
        return videoMillis;
    }

    public int totalTruth() {
        int sum = 0;
        for (EventType t : EventType.values()) {
            sum += statsOf(t).truth();
        }
        return sum;
    }

    public int totalCaught() {
        int sum = 0;
        for (EventType t : EventType.values()) {
            sum += statsOf(t).caught();
        }
        return sum;
    }

    public int totalMissed() {
        return totalTruth() - totalCaught();
    }

    public int totalFalseAlarms() {
        int sum = 0;
        for (EventType t : EventType.values()) {
            sum += statsOf(t).falseAlarms();
        }
        return sum;
    }

    /** Missed events plus false alarms: the number to make small when tuning. */
    public int totalErrors() {
        return totalMissed() + totalFalseAlarms();
    }

    /** False alarms per 10 minutes of video, or 0 for an empty clip. */
    public double falseAlarmsPer10Min() {
        return videoMillis <= 0 ? 0 : totalFalseAlarms() * 600_000.0 / videoMillis;
    }

    public EvaluationReport merge(EvaluationReport other) {
        EnumMap<EventType, TypeStats> merged = new EnumMap<>(EventType.class);
        for (EventType t : EventType.values()) {
            merged.put(t, statsOf(t).plus(other.statsOf(t)));
        }
        return new EvaluationReport(merged, videoMillis + other.videoMillis);
    }

    public EvaluationReport withVideoMillis(long millis) {
        return new EvaluationReport(stats, millis);
    }

    /** A text table for the console. */
    public String toTable() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "%-16s %5s %7s %7s %13s %15s %11s%n",
                "Event type", "Real", "Caught", "Missed", "False alarms", "Detection rate", "Mean delay"));
        for (EventType t : EventType.values()) {
            TypeStats s = statsOf(t);
            sb.append(String.format(Locale.ROOT, "%-16s %5d %7d %7d %13d %15s %11s%n",
                    t, s.truth(), s.caught(), s.missed(), s.falseAlarms(), percent(s.detectionRate()), seconds(s.meanDelaySeconds())));
        }
        double rate = totalTruth() == 0 ? Double.NaN : totalCaught() / (double) totalTruth();
        sb.append(String.format(Locale.ROOT, "%-16s %5d %7d %7d %13d %15s%n",
                "TOTAL", totalTruth(), totalCaught(), totalMissed(), totalFalseAlarms(), percent(rate)));
        sb.append(String.format(Locale.ROOT, "Video length %.0f s, false alarms per 10 min: %.1f%n",
                videoMillis / 1000.0, falseAlarmsPer10Min()));
        return sb.toString();
    }

    private static String percent(double value) {
        return Double.isNaN(value) ? "n/a" : String.format(Locale.ROOT, "%.0f%%", value * 100);
    }

    private static String seconds(double value) {
        return Double.isNaN(value) ? "n/a" : String.format(Locale.ROOT, "%.1f s", value);
    }
}
