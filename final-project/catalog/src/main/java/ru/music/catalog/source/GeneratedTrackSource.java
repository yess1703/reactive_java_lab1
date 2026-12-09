package ru.music.catalog.source;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.core.Single;
import ru.music.api.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

public final class GeneratedTrackSource implements TrackSource {
    public static final List<String> COUNTRIES = List.of("Россия", "Франция", "Бразилия", "Япония", "Канада");
    private static final String[] WORDS = {"Moon", "Ocean", "Echo", "Dream", "Sky", "Fire", "Light"};
    private final Scheduler scheduler;
    public GeneratedTrackSource(Scheduler scheduler) { this.scheduler = java.util.Objects.requireNonNull(scheduler); }

    /** One generated track per request, no prebuilt catalog and no artificial blocking. */
    public Flowable<Track> generate(GenerationSpec spec) {
        return Flowable.generate(() -> new Generator(spec.seed()), (Generator state, io.reactivex.rxjava3.core.Emitter<Track> out) -> {
            if (state.emitted == spec.failAfter()) out.onError(new IllegalStateException("Источник временно недоступен. Повторите загрузку."));
            else if (state.emitted == spec.count()) out.onComplete();
            else {
                out.onNext(state.next());
                if (state.emitted == spec.count()) out.onComplete();
            }
            return state;
        });
    }

    @Override public Flowable<Track> tracks(GenerationSpec spec) {
        Flowable<Track> source = generate(spec).subscribeOn(scheduler);
        if (spec.periodMillis() == 0) return source;
        // concatMapSingle has a prefetch of one; timer waits without occupying a thread.
        return source.concatMapSingle(track -> Single.timer(spec.periodMillis(), TimeUnit.MILLISECONDS, scheduler)
                .map(ignored -> track), 1);
    }

    private static final class Generator {
        private final Random random;
        private long emitted;
        Generator(long seed) { random = new Random(seed); }
        Track next() {
            long id = ++emitted;
            Artist artist = new Artist(id, "Artist " + word() + " " + id,
                    COUNTRIES.get(random.nextInt(COUNTRIES.size())));
            Album album = new Album(id, "Album " + word(), LocalDate.of(1980, 1, 1)
                    .plusDays(random.nextInt(16000)), artist);
            return new Track(id, "Track " + word() + " " + id, random.nextInt(30, 901),
                    Genre.values()[random.nextInt(Genre.values().length)], album,
                    new AudioFeatures(random.nextInt(40, 221), random.nextDouble(), random.nextDouble()),
                    List.of(random.nextBoolean() ? "focus" : "travel"));
        }
        String word() { return WORDS[random.nextInt(WORDS.length)]; }
    }
}
