package ru.music.catalog;

import io.reactivex.rxjava3.schedulers.TestScheduler;
import org.junit.jupiter.api.Test;
import ru.music.api.*;
import ru.music.catalog.service.ListeningBus;
import ru.music.catalog.source.GeneratedTrackSource;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ListeningBusTest {
    @Test void emitsExplicitEventsWithIdentityAndTimeWithoutReplay() {
        var tracks = new GeneratedTrackSource(new TestScheduler()).generate(new GenerationSpec(2, 42, 0, -1)).test().values();
        var snapshot = new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.READY, tracks, "OK");
        Instant now = Instant.parse("2026-12-09T15:00:00Z");
        var bus = new ListeningBus(Clock.fixed(now, ZoneOffset.UTC)); var first = bus.events().test();
        assertFalse(bus.record(snapshot, null)); first.assertNoValues();
        assertTrue(bus.record(snapshot, tracks.getFirst())); first.assertValueCount(1);
        var late = bus.events().test(); late.assertNoValues();
        assertTrue(bus.record(snapshot, tracks.getFirst())); first.assertValueCount(2); late.assertValueCount(1);
        ListeningEvent event = first.values().getFirst();
        assertEquals(snapshot.sessionId(), event.catalogSessionId()); assertEquals(now, event.occurredAt());
        assertEquals(tracks.getFirst(), event.track()); assertNotEquals(event.eventId(), first.values().getLast().eventId());
        assertFalse(bus.record(new CatalogSnapshot(UUID.randomUUID(), CatalogSnapshot.Phase.READY, List.of(), "Empty"), tracks.getFirst()));
        bus.close(); bus.close(); assertFalse(bus.record(snapshot, tracks.getFirst())); first.assertComplete(); late.assertComplete();
    }
}
