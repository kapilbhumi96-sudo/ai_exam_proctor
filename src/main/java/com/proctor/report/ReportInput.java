package com.proctor.report;

import com.proctor.risk.RiskConfig;
import com.proctor.risk.RiskResult;
import com.proctor.rules.RuleConfig;
import com.proctor.storage.StoredEvent;

import java.util.List;

/**
 * Everything a report is based on: one session, its events, and its risk result. Times are epoch milliseconds.
 *
 * @param endedAtMillis -1 if the session was never closed
 */
public record ReportInput(long sessionId, String candidateName, long startedAtMillis, long endedAtMillis,
                          RiskResult risk, List<StoredEvent> events, RuleConfig rules, RiskConfig riskConfig) {

    public ReportInput {
        events = List.copyOf(events);
    }

    /** Session length in milliseconds. For a session that was never closed, up to the end of its last event. */
    public long durationMillis() {
        if (endedAtMillis >= 0) {
            return Math.max(0, endedAtMillis - startedAtMillis);
        }
        long lastEnd = startedAtMillis;
        for (StoredEvent e : events) {
            lastEnd = Math.max(lastEnd, e.endMillis());
        }
        return lastEnd - startedAtMillis;
    }
}
