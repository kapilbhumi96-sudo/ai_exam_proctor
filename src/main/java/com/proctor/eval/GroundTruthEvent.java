package com.proctor.eval;

import com.proctor.rules.EventType;

/** Something that really happened in a recorded clip, as written in its labels file. Times in milliseconds. */
public record GroundTruthEvent(EventType type, long startMillis, long endMillis) {

    public GroundTruthEvent {
        if (endMillis <= startMillis) {
            throw new IllegalArgumentException("end must be after start");
        }
    }
}
