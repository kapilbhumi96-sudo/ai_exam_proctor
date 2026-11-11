package com.proctor.storage;

import com.proctor.risk.RiskConfig;
import com.proctor.risk.RiskResult;
import com.proctor.risk.RiskTracker;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Behaviour every EventStore must have. Subclasses say which implementation to test. */
abstract class EventStoreContractTest {

    abstract EventStore newStore();

    private static EventUpdate ended(EventType type, long startMs, long endMs, String detail) {
        return new EventUpdate(EventUpdate.Kind.ENDED, type, startMs, endMs, detail);
    }

    @Test
    void savesEventsAndReadsThemBack() {
        try (EventStore store = newStore()) {
            long session = store.openSession("asha", 1_000);
            store.saveEvent(session, ended(EventType.LOOKING_AWAY, 5_000, 9_500, "peak yaw 41, peak pitch 6"));

            List<StoredEvent> events = store.eventsFor(session);

            assertEquals(1, events.size());
            StoredEvent e = events.get(0);
            assertEquals(session, e.sessionId());
            assertEquals(EventType.LOOKING_AWAY, e.type());
            assertEquals(5_000, e.startMillis());
            assertEquals(9_500, e.endMillis());
            assertEquals(4_500, e.durationMillis());
            assertEquals("peak yaw 41, peak pitch 6", e.detail());
        }
    }

    @Test
    void eventsAreReturnedInTheOrderTheyBegan() {
        try (EventStore store = newStore()) {
            long session = store.openSession("asha", 0);
            store.saveEvent(session, ended(EventType.NO_FACE, 20_000, 25_000, ""));
            store.saveEvent(session, ended(EventType.LOOKING_AWAY, 5_000, 8_000, ""));

            List<StoredEvent> events = store.eventsFor(session);

            assertEquals(EventType.LOOKING_AWAY, events.get(0).type());
            assertEquals(EventType.NO_FACE, events.get(1).type());
        }
    }

    @Test
    void eventsOfOtherSessionsAreNotMixedIn() {
        try (EventStore store = newStore()) {
            long first = store.openSession("asha", 0);
            long second = store.openSession("ravi", 10);
            store.saveEvent(first, ended(EventType.NO_FACE, 0, 4_000, ""));

            assertEquals(1, store.eventsFor(first).size());
            assertTrue(store.eventsFor(second).isEmpty());
        }
    }

    @Test
    void onlyEndedUpdatesCanBeSaved() {
        try (EventStore store = newStore()) {
            long session = store.openSession("asha", 0);
            EventUpdate started = new EventUpdate(EventUpdate.Kind.STARTED, EventType.NO_FACE, 0, 3_000, "");

            assertThrows(IllegalArgumentException.class, () -> store.saveEvent(session, started));
        }
    }

    @Test
    void closingASessionStoresItsRisk() {
        try (EventStore store = newStore()) {
            long session = store.openSession("asha", 1_000);
            assertTrue(store.session(session).orElseThrow().isOpen());

            RiskTracker tracker = new RiskTracker(RiskConfig.defaults());
            tracker.recordEnded(ended(EventType.MULTIPLE_FACES, 0, 60_000, ""));
            RiskResult risk = tracker.snapshot(Map.of(), 70_000);
            store.closeSession(session, 70_000, risk);

            SessionRecord record = store.session(session).orElseThrow();
            assertFalse(record.isOpen());
            assertEquals("asha", record.candidate());
            assertEquals(1_000, record.startedAtMillis());
            assertEquals(70_000, record.endedAtMillis());
            assertEquals(30.0, record.riskScore(), 1e-9);
            assertEquals("MODERATE", record.riskLevel());
        }
    }

    @Test
    void sessionsAreListedNewestFirstAndUnknownIdsAreEmpty() {
        try (EventStore store = newStore()) {
            long first = store.openSession("asha", 0);
            long second = store.openSession("ravi", 10);

            List<SessionRecord> all = store.sessions();

            assertEquals(2, all.size());
            assertEquals(second, all.get(0).id());
            assertEquals(first, all.get(1).id());
            assertTrue(store.session(999).isEmpty());
            assertTrue(store.eventsFor(999).isEmpty());
        }
    }
}
