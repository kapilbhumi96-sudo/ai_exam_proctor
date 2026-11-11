package com.proctor.storage;

import com.proctor.risk.RiskResult;
import com.proctor.rules.EventUpdate;

import java.util.List;
import java.util.Optional;

/** Where sessions and their events are kept. Implementations: SQLite (real) and in-memory (tests, fallback). */
public interface EventStore extends AutoCloseable {

    /** Starts a new session and returns its id. */
    long openSession(String candidate, long startedAtMillis);

    /** Saves a finished event. Only ENDED updates are accepted; anything else throws IllegalArgumentException. */
    void saveEvent(long sessionId, EventUpdate ended);

    /** Marks the session as finished and stores its final risk. */
    void closeSession(long sessionId, long endedAtMillis, RiskResult finalRisk);

    /** Events of one session, in the order they began. */
    List<StoredEvent> eventsFor(long sessionId);

    Optional<SessionRecord> session(long sessionId);

    /** All sessions, newest first. */
    List<SessionRecord> sessions();

    @Override
    void close();
}
