package ru.music.api;

import io.reactivex.rxjava3.core.Flowable;

/** Cold source: each subscription starts an independent deterministic generation. */
public interface TrackSource {
    Flowable<Track> tracks(GenerationSpec spec);
}
