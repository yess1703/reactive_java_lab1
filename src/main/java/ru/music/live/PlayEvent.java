package ru.music.live;

import java.util.Objects;
import ru.music.Track;

/** Одно событие прослушивания в живом потоке. */
public record PlayEvent(Track track, long timestampMillis) {
    public PlayEvent {
        Objects.requireNonNull(track, "track");
        if (timestampMillis < 0) {
            throw new IllegalArgumentException("Метка времени не может быть отрицательной");
        }
    }
}
