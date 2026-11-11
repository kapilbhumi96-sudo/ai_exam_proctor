package com.proctor.storage;

import com.proctor.rules.EventType;

/** One finished event as saved in the database. Times are epoch milliseconds. */
public record StoredEvent(long id, long sessionId, EventType type,
                          long startMillis, long endMillis, long durationMillis, String detail) {
}
