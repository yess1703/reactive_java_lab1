package ru.music.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record CatalogSnapshot(UUID sessionId, Phase phase, List<Track> tracks, String message) {
    public enum Phase { IDLE, LOADING, READY, STOPPED, ERROR }
    public CatalogSnapshot {
        Objects.requireNonNull(sessionId); Objects.requireNonNull(phase);
        tracks = List.copyOf(tracks); Objects.requireNonNull(message);
    }
}
