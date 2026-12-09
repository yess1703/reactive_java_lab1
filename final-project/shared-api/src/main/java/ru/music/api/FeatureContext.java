package ru.music.api;

import io.reactivex.rxjava3.core.Observable;
import java.util.Objects;

/** Snapshots replay the current value; listening events are live, without replay. */
public record FeatureContext(Observable<CatalogSnapshot> catalog, Observable<ListeningEvent> listenings) {
    public FeatureContext { Objects.requireNonNull(catalog); Objects.requireNonNull(listenings); }
}
