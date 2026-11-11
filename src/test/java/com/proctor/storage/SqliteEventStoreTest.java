package com.proctor.storage;

import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SqliteEventStoreTest extends EventStoreContractTest {

    @Override
    EventStore newStore() {
        return SqliteEventStore.inMemory();
    }

    @Test
    void dataSurvivesClosingAndReopeningTheFile() throws IOException {
        Path dir = Files.createTempDirectory("proctor-test");
        Path file = dir.resolve("nested").resolve("test.db");
        long session;

        try (SqliteEventStore store = SqliteEventStore.open(file)) {
            session = store.openSession("asha", 1_000);
            store.saveEvent(session, new EventUpdate(EventUpdate.Kind.ENDED, EventType.NO_FACE, 2_000, 8_000, ""));
        }

        try (SqliteEventStore reopened = SqliteEventStore.open(file)) {
            assertEquals(1, reopened.sessions().size());
            assertEquals(1, reopened.eventsFor(session).size());
            assertEquals(6_000, reopened.eventsFor(session).get(0).durationMillis());
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(file.getParent());
            Files.deleteIfExists(dir);
        }
    }
}
