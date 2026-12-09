package ru.music.api;

public record Artist(long id, String name, String country) {
    public Artist {
        if (id <= 0 || name == null || name.isBlank() || country == null || country.isBlank())
            throw new IllegalArgumentException("Некорректный исполнитель");
    }
}
