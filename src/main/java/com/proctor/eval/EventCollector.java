package com.proctor.eval;

import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Pairs STARTED and ENDED updates into complete DetectedEvents. */
public class EventCollector {

    private final EnumMap<EventType, Long> alertTimes = new EnumMap<>(EventType.class);
    private final List<DetectedEvent> events = new ArrayList<>();

    public void accept(EventUpdate update) {
        if (update.kind() == EventUpdate.Kind.STARTED) {
            alertTimes.put(update.type(), update.atMillis());
        } else {
            long alertAt = alertTimes.getOrDefault(update.type(), update.startMillis());
            events.add(new DetectedEvent(update.type(), update.startMillis(), update.atMillis(), alertAt));
            alertTimes.remove(update.type());
        }
    }

    public List<DetectedEvent> events() {
        return List.copyOf(events);
    }
}
