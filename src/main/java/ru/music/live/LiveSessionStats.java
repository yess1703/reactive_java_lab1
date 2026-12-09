package ru.music.live;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import ru.music.Genre;

/** Неизменяемый снимок статистики живой сессии. */
public record LiveSessionStats(
        long eventCount,
        long totalDurationSeconds,
        long totalCatalogPlayCount,
        Map<Genre, Long> eventsByGenre,
        Map<String, Long> eventsByCountry,
        List<TrackHit> topTracks,
        List<PlayEvent> recentEvents,
        long droppedCount,
        String status) {

    public LiveSessionStats {
        EnumMap<Genre, Long> genres = new EnumMap<>(Genre.class);
        for (Genre genre : Genre.values()) {
            genres.put(genre, eventsByGenre == null ? 0L : eventsByGenre.getOrDefault(genre, 0L));
        }
        eventsByGenre = Collections.unmodifiableMap(genres);
        eventsByCountry = Collections.unmodifiableMap(new TreeMap<>(
                eventsByCountry == null ? Map.of() : eventsByCountry));
        topTracks = List.copyOf(topTracks == null ? List.of() : topTracks);
        recentEvents = List.copyOf(recentEvents == null ? List.of() : recentEvents);
        status = Objects.requireNonNullElse(status, "idle");
        if (eventCount < 0 || totalDurationSeconds < 0 || totalCatalogPlayCount < 0 || droppedCount < 0) {
            throw new IllegalArgumentException("Счётчики статистики не могут быть отрицательными");
        }
    }

    public static LiveSessionStats empty() {
        return new LiveSessionStats(0, 0, 0, Map.of(), Map.of(), List.of(), List.of(), 0, "idle");
    }

    public double averageDurationSeconds() {
        return eventCount == 0 ? 0.0 : (double) totalDurationSeconds / eventCount;
    }

    public LiveSessionStats withStatus(String newStatus) {
        return new LiveSessionStats(eventCount, totalDurationSeconds, totalCatalogPlayCount,
                eventsByGenre, eventsByCountry, topTracks, recentEvents, droppedCount, newStatus);
    }

    public LiveSessionStats withDroppedCount(long drops) {
        return new LiveSessionStats(eventCount, totalDurationSeconds, totalCatalogPlayCount,
                eventsByGenre, eventsByCountry, topTracks, recentEvents, drops, status);
    }
}
