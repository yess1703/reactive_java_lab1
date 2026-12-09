package ru.music.api;

import java.time.LocalDate;
import java.util.Objects;

public record Album(long id, String title, LocalDate releaseDate, Artist artist) {
    public Album {
        if (id <= 0 || title == null || title.isBlank()) throw new IllegalArgumentException("Некорректный альбом");
        Objects.requireNonNull(releaseDate); Objects.requireNonNull(artist);
    }
}
