package ru.music.catalog.service;

import ru.music.api.Genre;
import java.util.Locale;

public record CatalogFilter(String query, Genre genre, String country, Sort sort) {
    public enum Sort { ORIGINAL, TITLE, DURATION }
    public CatalogFilter {
        query = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        country = country == null ? "" : country;
        java.util.Objects.requireNonNull(sort);
    }
    public static CatalogFilter all() { return new CatalogFilter("", null, "", Sort.ORIGINAL); }
}
