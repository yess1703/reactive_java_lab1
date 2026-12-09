package ru.music.api;

import java.util.List;
import java.util.Objects;

public record Track(long id, String title, int durationSeconds, Genre genre,
                    Album album, AudioFeatures audioFeatures, List<String> tags) {
    public Track {
        if (id <= 0 || title == null || title.isBlank() || durationSeconds <= 0)
            throw new IllegalArgumentException("Некорректный трек");
        Objects.requireNonNull(genre); Objects.requireNonNull(album); Objects.requireNonNull(audioFeatures);
        tags = List.copyOf(tags);
        if (tags.stream().anyMatch(String::isBlank)) throw new IllegalArgumentException("Пустой тег");
    }
    public Artist artist() { return album.artist(); }
}
