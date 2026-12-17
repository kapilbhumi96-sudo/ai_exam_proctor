package com.proctor.report;

import com.proctor.risk.RiskConfig;
import com.proctor.risk.RiskLevel;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;
import com.proctor.storage.EventStore;
import com.proctor.storage.InMemoryEventStore;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReportInputBuilderTest {

    @Test
    void loadsTheSessionAndWorksOutTheRiskFromItsEvents() throws Exception {
        ReportInput input = ReportTestData.sampleInput();

        assertEquals(1, input.sessionId());
        assertEquals("asha", input.candidateName());
        assertEquals(252_000, input.durationMillis());
        assertEquals(2, input.events().size());
        assertEquals(RiskLevel.LOW, input.risk().level());
        assertEquals(12.62, input.risk().score(), 1e-9);
        assertEquals(1, input.risk().countOf(EventType.LOOKING_AWAY));
        assertEquals(8_000, input.risk().durationOf(EventType.NO_FACE));
    }

    @Test
    void aSessionThatWasNeverClosedEndsWithItsLastEvent() throws Exception {
        EventStore store = new InMemoryEventStore();
        long id = store.openSession("ravi", 1_000);
        store.saveEvent(id, new EventUpdate(EventUpdate.Kind.ENDED, EventType.NO_FACE, 5_000, 9_000, ""));

        ReportInput input = ReportInputBuilder.build(store, id, RuleConfig.defaults(), RiskConfig.defaults());

        assertEquals(8_000, input.durationMillis());
    }

    @Test
    void anUnknownSessionIsAnError() {
        EventStore store = new InMemoryEventStore();

        ReportException e = assertThrows(ReportException.class,
                () -> ReportInputBuilder.build(store, 42, RuleConfig.defaults(), RiskConfig.defaults()));

        assertEquals("There is no session #42 in the database.", e.getMessage());
    }
}
