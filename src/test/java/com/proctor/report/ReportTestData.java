package com.proctor.report;

import com.proctor.risk.RiskConfig;
import com.proctor.risk.RiskTracker;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;
import com.proctor.storage.EventStore;
import com.proctor.storage.InMemoryEventStore;

import java.util.Map;

/** Ready-made sessions for the report tests. */
final class ReportTestData {

    static final long START = 1_000_000L;

    private ReportTestData() {
    }

    static EventUpdate ended(EventType type, long startOffsetMs, long endOffsetMs, String detail) {
        return new EventUpdate(EventUpdate.Kind.ENDED, type, START + startOffsetMs, START + endOffsetMs, detail);
    }

    /** A 4:12 session for "asha" with one look-away (5.4 s) and one no-face (8 s). Risk LOW, score 12.6. */
    static EventStore storeWithSampleSession() {
        return store(ended(EventType.LOOKING_AWAY, 12_400, 17_800, "peak yaw 41, peak pitch 6"),
                ended(EventType.NO_FACE, 40_000, 48_000, ""));
    }

    static EventStore store(EventUpdate... events) {
        EventStore store = new InMemoryEventStore();
        long id = store.openSession("asha", START);
        RiskTracker tracker = new RiskTracker(RiskConfig.defaults());
        for (EventUpdate e : events) {
            store.saveEvent(id, e);
            tracker.recordEnded(e);
        }
        store.closeSession(id, START + 252_000, tracker.snapshot(Map.of(), START + 252_000));
        return store;
    }

    static ReportInput input(EventStore store) throws ReportException {
        return ReportInputBuilder.build(store, 1, RuleConfig.defaults(), RiskConfig.defaults());
    }

    static ReportInput sampleInput() throws ReportException {
        return input(storeWithSampleSession());
    }

    static ReportInput emptyInput() throws ReportException {
        return input(store());
    }

    /** Two long multiple-face events: risk HIGH, score 60. */
    static ReportInput highRiskInput() throws ReportException {
        return input(store(ended(EventType.MULTIPLE_FACES, 10_000, 70_000, "peak 2 faces"),
                ended(EventType.MULTIPLE_FACES, 100_000, 160_000, "peak 3 faces")));
    }

    static ReportConfig config(String apiKey) {
        return new ReportConfig(apiKey, "gemini-test", 30, false, 60);
    }
}
