package ru.music.catalog.service;

import ru.music.api.*;
import java.util.List;

public record CatalogViewState(CatalogSnapshot snapshot, List<Track> visible) {
    public CatalogViewState { visible = List.copyOf(visible); }
}
