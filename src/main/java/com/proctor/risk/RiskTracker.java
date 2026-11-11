package com.proctor.risk;

import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;

import java.util.EnumMap;
import java.util.Map;

/**
 * Adds up risk points while a session runs. Feed it every ENDED event; ask for a snapshot at any time.
 * A snapshot also counts events that are still running (their duration so far), so the displayed score
 * rises while something suspicious is happening. Pure Java.
 */
public class RiskTracker {

    private final RiskConfig config;
    private final EnumMap<EventType, Integer> counts = new EnumMap<>(EventType.class);
    private final EnumMap<EventType, Long> durations = new EnumMap<>(EventType.class);
    private double score;

    public RiskTracker(RiskConfig config) {
        this.config = config;
    }

    public void recordEnded(EventUpdate ended) {
        if (ended.kind() != EventUpdate.Kind.ENDED) {
            throw new IllegalArgumentException("only ENDED updates can be recorded");
        }
        counts.merge(ended.type(), 1, Integer::sum);
        durations.merge(ended.type(), ended.durationMillis(), Long::sum);
        score += config.points(ended.type(), ended.durationMillis());
    }

    /**
     * @param activeStarts events that are running right now, mapped to when they began
     * @param nowMillis    the current time, used to measure how long the running events have lasted
     */
    public RiskResult snapshot(Map<EventType, Long> activeStarts, long nowMillis) {
        EnumMap<EventType, Integer> snapCounts = new EnumMap<>(counts);
        EnumMap<EventType, Long> snapDurations = new EnumMap<>(durations);
        double snapScore = score;

        for (Map.Entry<EventType, Long> active : activeStarts.entrySet()) {
            long duration = Math.max(0, nowMillis - active.getValue());
            snapCounts.merge(active.getKey(), 1, Integer::sum);
            snapDurations.merge(active.getKey(), duration, Long::sum);
            snapScore += config.points(active.getKey(), duration);
        }
        return new RiskResult(snapScore, config.levelFor(snapScore), snapCounts, snapDurations);
    }
}
