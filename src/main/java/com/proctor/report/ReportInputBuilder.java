package com.proctor.report;

import com.proctor.risk.RiskConfig;
import com.proctor.risk.RiskResult;
import com.proctor.risk.RiskTracker;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;
import com.proctor.storage.EventStore;
import com.proctor.storage.SessionRecord;
import com.proctor.storage.StoredEvent;

import java.util.List;
import java.util.Map;

/** Loads a session from the database and works out its risk from the stored events. */
public final class ReportInputBuilder {

    private ReportInputBuilder() {
    }

    public static ReportInput build(EventStore store, long sessionId, RuleConfig rules, RiskConfig riskConfig)
            throws ReportException {
        SessionRecord session = store.session(sessionId)
                .orElseThrow(() -> new ReportException("There is no session #" + sessionId + " in the database."));
        List<StoredEvent> events = store.eventsFor(sessionId);

        RiskTracker tracker = new RiskTracker(riskConfig);
        for (StoredEvent e : events) {
            tracker.recordEnded(new EventUpdate(EventUpdate.Kind.ENDED, e.type(), e.startMillis(), e.endMillis(), e.detail()));
        }
        RiskResult risk = tracker.snapshot(Map.of(), session.endedAtMillis());

        return new ReportInput(session.id(), session.candidate(), session.startedAtMillis(),
                session.endedAtMillis(), risk, events, rules, riskConfig);
    }
}
