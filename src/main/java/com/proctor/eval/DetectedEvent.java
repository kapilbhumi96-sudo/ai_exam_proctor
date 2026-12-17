package com.proctor.eval;

import com.proctor.rules.EventType;

/**
 * An event the app reported. startMillis is when the condition began, alertMillis is when the alert
 * fired (after the grace period), endMillis is when it ended.
 */
public record DetectedEvent(EventType type, long startMillis, long endMillis, long alertMillis) {
}
