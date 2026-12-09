package ru.music.live;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Scheduler;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import ru.music.Genre;
import ru.music.Track;

/** Накопление снимков {@link LiveSessionStats} из потока событий. */
public final class LiveStatisticsAggregator {
    private final int topN;
    private final int recentLimit;

    public LiveStatisticsAggregator(int topN, int recentLimit) {
        if (topN <= 0 || recentLimit <= 0) {
            throw new IllegalArgumentException("topN и recentLimit должны быть положительными");
        }
        this.topN = topN;
        this.recentLimit = recentLimit;
    }

    public LiveSessionStats empty() {
        return LiveSessionStats.empty();
    }

    /** Мутабельный накопитель для {@code scan}; наружу отдаёт immutable-снимки. */
    public final class Builder {
        private long eventCount;
        private long totalDurationSeconds;
        private long totalCatalogPlayCount;
        private final EnumMap<Genre, Long> genres = new EnumMap<>(Genre.class);
        private final Map<String, Long> countries = new HashMap<>();
        private final Map<Long, Long> hitsByTrackId = new HashMap<>();
        private final Map<Long, Track> trackById = new HashMap<>();
        private final ArrayList<PlayEvent> recent = new ArrayList<>();
        private String status = "running";

        public Builder() {
            for (Genre genre : Genre.values()) {
                genres.put(genre, 0L);
            }
        }

        public Builder add(PlayEvent event) {
            Track track = event.track();
            eventCount++;
            totalDurationSeconds += track.durationSeconds();
            totalCatalogPlayCount += track.playCount();
            genres.merge(track.genre(), 1L, Long::sum);
            countries.merge(track.artist().country(0), 1L, Long::sum);
            hitsByTrackId.merge(track.id(), 1L, Long::sum);
            trackById.put(track.id(), track);
            recent.add(event);
            while (recent.size() > recentLimit) {
                recent.remove(0);
            }
            return this;
        }

        public Builder status(String value) {
            this.status = Objects.requireNonNull(value, "status");
            return this;
        }

        public LiveSessionStats snapshot(long droppedCount) {
            List<TrackHit> top = hitsByTrackId.entrySet().stream()
                    .sorted(Comparator.<Map.Entry<Long, Long>>comparingLong(Map.Entry::getValue)
                            .reversed()
                            .thenComparingLong(Map.Entry::getKey))
                    .limit(topN)
                    .map(entry -> TrackHit.from(trackById.get(entry.getKey()), entry.getValue()))
                    .toList();
            return new LiveSessionStats(eventCount, totalDurationSeconds, totalCatalogPlayCount,
                    genres, countries, top, recent, droppedCount, status);
        }
    }

    public Flowable<LiveSessionStats> live(Flowable<PlayEvent> events, AtomicLong dropped,
                                           long sampleMillis, Scheduler sampleScheduler) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(dropped, "dropped");
        Objects.requireNonNull(sampleScheduler, "sampleScheduler");
        if (sampleMillis < 0) {
            throw new IllegalArgumentException("sampleMillis не может быть отрицательным");
        }

        Flowable<LiveSessionStats> scanned = events.scanWith(Builder::new, (builder, event) -> {
            builder.add(event);
            return builder;
        }).skip(1).map(builder -> builder.snapshot(dropped.get()));

        if (sampleMillis == 0) {
            return scanned;
        }
        return scanned.sample(sampleMillis, TimeUnit.MILLISECONDS, sampleScheduler, true);
    }
}
