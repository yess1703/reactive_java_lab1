package ru.music.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Explicit simulated listening, never a claim that audio was played. */
public record ListeningEvent(UUID eventId, UUID catalogSessionId, Track track, Instant occurredAt) {
    public ListeningEvent {
        Objects.requireNonNull(eventId); Objects.requireNonNull(catalogSessionId);
        Objects.requireNonNull(track); Objects.requireNonNull(occurredAt);
    }
}
