package com.proctor.storage;

import com.proctor.risk.RiskResult;
import com.proctor.rules.EventUpdate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps everything in memory, so it is lost when the program ends. Used in tests and as a fallback. */
public class InMemoryEventStore implements EventStore {

    private final Map<Long, SessionRecord> sessions = new LinkedHashMap<>();
    private final List<StoredEvent> events = new ArrayList<>();
    private long nextSessionId = 1;
    private long nextEventId = 1;

    @Override
    public long openSession(String candidate, long startedAtMillis) {
        long id = nextSessionId++;
        sessions.put(id, new SessionRecord(id, candidate, startedAtMillis, -1, 0, ""));
        return id;
    }

    @Override
    public void saveEvent(long sessionId, EventUpdate ended) {
        if (ended.kind() != EventUpdate.Kind.ENDED) {
            throw new IllegalArgumentException("only ENDED updates can be saved");
        }
        events.add(new StoredEvent(nextEventId++, sessionId, ended.type(), ended.startMillis(),
                ended.atMillis(), ended.durationMillis(), ended.detail()));
    }

    @Override
    public void closeSession(long sessionId, long endedAtMillis, RiskResult finalRisk) {
        SessionRecord old = sessions.get(sessionId);
        if (old != null) {
            sessions.put(sessionId, new SessionRecord(old.id(), old.candidate(), old.startedAtMillis(),
                    endedAtMillis, finalRisk.score(), finalRisk.level().name()));
        }
    }

    @Override
    public List<StoredEvent> eventsFor(long sessionId) {
        List<StoredEvent> result = new ArrayList<>();
        for (StoredEvent e : events) {
            if (e.sessionId() == sessionId) {
                result.add(e);
            }
        }
        result.sort((a, b) -> a.startMillis() != b.startMillis()
                ? Long.compare(a.startMillis(), b.startMillis())
                : Long.compare(a.id(), b.id()));
        return result;
    }

    @Override
    public Optional<SessionRecord> session(long sessionId) {
        return Optional.ofNullable(sessions.get(sessionId));
    }

    @Override
    public List<SessionRecord> sessions() {
        List<SessionRecord> result = new ArrayList<>(sessions.values());
        result.sort((a, b) -> Long.compare(b.id(), a.id()));
        return result;
    }

    @Override
    public void close() {
        // nothing to release
    }
}
