package ru.music.catalog.service;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.subjects.*;
import ru.music.api.*;
import java.time.Clock;
import java.util.UUID;

/** Publishes user actions only. Aggregation and charts belong to the second module. */
public final class ListeningBus implements AutoCloseable {
    private final Subject<ListeningEvent> events = PublishSubject.<ListeningEvent>create().toSerialized();
    private final Clock clock;
    private boolean closed;
    public ListeningBus(Clock clock) { this.clock = java.util.Objects.requireNonNull(clock); }
    public Observable<ListeningEvent> events() { return events.hide(); }
    public boolean record(CatalogSnapshot snapshot, Track track) {
        if (closed || track == null || !snapshot.tracks().contains(track)) return false;
        events.onNext(new ListeningEvent(UUID.randomUUID(), snapshot.sessionId(), track, clock.instant()));
        return true;
    }
    @Override public void close() { if (!closed) { closed = true; events.onComplete(); } }
}
