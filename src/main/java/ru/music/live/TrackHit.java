package ru.music.live;

import java.util.Objects;
import ru.music.Genre;
import ru.music.Track;

/** Трек и число прослушиваний в текущей сессии. */
public record TrackHit(long trackId, String title, String artistName, Genre genre, long hits) {
    public TrackHit {
        if (trackId <= 0 || hits <= 0) {
            throw new IllegalArgumentException("Идентификатор и число попаданий должны быть положительными");
        }
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(artistName, "artistName");
        Objects.requireNonNull(genre, "genre");
    }

    public static TrackHit from(Track track, long hits) {
        return new TrackHit(track.id(), track.title(), track.artist().name(), track.genre(), hits);
    }
}
