package com.proctor.storage;

class InMemoryEventStoreTest extends EventStoreContractTest {

    @Override
    EventStore newStore() {
        return new InMemoryEventStore();
    }
}
