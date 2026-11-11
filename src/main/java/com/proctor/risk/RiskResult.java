package com.proctor.risk;

import com.proctor.rules.EventType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** The risk of a session at one moment: score, level, and per-type counts and total durations. */
public record RiskResult(double score, RiskLevel level,
                         Map<EventType, Integer> eventCounts,
                         Map<EventType, Long> totalDurationMillis) {

    public RiskResult {
        EnumMap<EventType, Integer> counts = new EnumMap<>(EventType.class);
        counts.putAll(eventCounts);
        EnumMap<EventType, Long> durations = new EnumMap<>(EventType.class);
        durations.putAll(totalDurationMillis);
        eventCounts = Collections.unmodifiableMap(counts);
        totalDurationMillis = Collections.unmodifiableMap(durations);
    }

    public int countOf(EventType type) {
        return eventCounts.getOrDefault(type, 0);
    }

    public long durationOf(EventType type) {
        return totalDurationMillis.getOrDefault(type, 0L);
    }

    public int totalEvents() {
        int total = 0;
        for (int c : eventCounts.values()) {
            total += c;
        }
        return total;
    }

    /** For example: Risk: MODERATE (23.4) */
    public String summaryLine() {
        return String.format(Locale.ROOT, "Risk: %s (%.1f)", level, score);
    }
}
